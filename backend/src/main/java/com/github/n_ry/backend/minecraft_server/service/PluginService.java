package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.PluginOverview;
import com.github.n_ry.backend.minecraft_server.dto.PluginOverview.Plugin;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.multipart.MultipartFile;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Paper 系のサーバーのプラグイン。稼働中に安全に読み込み直す方法が無いため、
 * ファイルの追加・削除だけを行い、反映は次の起動に任せる。
 */
@Service
public class PluginService {
    static final String FOLDER = "plugins";

    /** パスの区切りや、URL で送れない文字を含まない名前 */
    private static final Pattern SAFE_FILE = Pattern.compile("[^/\\\\:*?\"<>|%;\\p{Cntrl}]+");
    /** サーバーが受け付けるプラグイン名。データフォルダの名前にもなる */
    private static final Pattern PLUGIN_NAME = Pattern.compile("[A-Za-z0-9_.-]+");
    private static final int MAX_DESCRIPTION_BYTES = 1024 * 1024;

    private final WorldLocator worldLocator;
    private final WorldTaskRunner runner;
    private final MinecraftServerService server;

    /** 今動いているサーバーが起動した時点の、jar ごとの状態 */
    private long loadedBy = -1;
    private Map<String, String> loaded = Map.of();

    public PluginService(WorldLocator worldLocator, WorldTaskRunner runner, MinecraftServerService server) {
        this.worldLocator = worldLocator;
        this.runner = runner;
        this.server = server;
    }

    /** jar の中の plugin.yml（paper-plugin.yml）から読み取った内容 */
    record Description(String name, String version, String description,
                       List<String> authors, List<String> depends, List<String> provides) {}

    /** bukkit.yml は Paper 系のサーバーが最初の起動で作る */
    public boolean isSupported() {
        return Files.isRegularFile(worldLocator.dataDir().resolve("bukkit.yml"));
    }

    public PluginOverview overview(boolean canDownload, boolean canManage) throws IOException {
        if (!isSupported()) return new PluginOverview(false, false, List.of(), List.of(), canDownload, canManage);

        Map<String, String> current = state();
        Map<String, String> started = rememberLoaded(current);

        Map<Path, Description> descriptions = new HashMap<>();
        Set<String> available = new HashSet<>();
        List<Path> jars = jars();
        for (Path jar : jars) {
            Description description = read(jar);
            descriptions.put(jar, description);
            if (description == null) continue;
            available.add(description.name());
            available.addAll(description.provides());
        }

        List<Plugin> plugins = jars.stream().map(jar -> {
            String file = jar.getFileName().toString();
            Description d = descriptions.get(jar);
            boolean pending = started != null && !Objects.equals(started.get(file), current.get(file));
            if (d == null) return new Plugin(file, null, null, null, List.of(), List.of(), pending);

            List<String> missing = d.depends().stream().filter(name -> !available.contains(name)).toList();
            return new Plugin(file, d.name(), d.version(), d.description(), d.authors(), missing, pending);
        }).toList();

        List<String> removals = started == null ? List.of() : started.keySet().stream()
                .filter(file -> !current.containsKey(file))
                .sorted(String.CASE_INSENSITIVE_ORDER)
                .toList();
        return new PluginOverview(true, started != null, plugins, removals, canDownload, canManage);
    }

    public void add(MultipartFile file) throws IOException {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        requireJarName(name);
        requireSupported();
        WorldTaskRunner.requireSpace(worldLocator.dataDir(), file.getSize());

        Path part = createPart();
        try {
            file.transferTo(part);
            addAll(Map.of(name, part));
        } finally {
            Files.deleteIfExists(part);
        }
    }

    /** 書きかけのものをサーバーに読まれないよう、確かめるまではデータフォルダの直下に隠しておく */
    Path createPart() throws IOException {
        return Files.createTempFile(worldLocator.dataDir(), ".plugin", ".part");
    }

    /**
     * 一時ファイルとして用意した jar を、すべて確かめてからまとめて置く。一時ファイルは呼び出し側が消す。
     * 同じプラグインの別のファイル（古いバージョンなど）は置き換える。
     * 両方が残ると、サーバーが同じ名前のプラグインとして読み込みに失敗する。
     *
     * @param parts 置くときのファイル名と、その一時ファイル
     */
    void addAll(Map<String, Path> parts) throws IOException {
        // 同じプラグインを一度に 2 つ置くと、どちらが残るか決まらないため、名前が重なるものは断る
        Set<String> names = verify(parts);
        runner.runExclusively(() -> {
            place(parts, names);
            return null;
        });
    }

    /** WorldTaskRunner.start の中で、続けて置く（すでに他の処理を止めているため、待たない） */
    void addAllWithinTask(Map<String, Path> parts) throws IOException {
        place(parts, verify(parts));
    }

    /** @return 置くプラグインの名前（小文字） */
    private Set<String> verify(Map<String, Path> parts) throws IOException {
        requireSupported();
        Set<String> names = new HashSet<>();
        for (Map.Entry<String, Path> entry : parts.entrySet()) {
            requireJarName(entry.getKey());
            Description description;
            try (ZipFile zip = WorldArchive.open(entry.getValue())) {
                WorldArchive.verify(zip);
                description = describe(zip);
            } catch (ZipException e) {
                throw invalid();
            }
            if (description == null || !names.add(description.name().toLowerCase(Locale.ROOT))) throw invalid();
        }
        return names;
    }

    private void place(Map<String, Path> parts, Set<String> names) throws IOException {
        rememberLoaded(state());
        Path dir = Files.createDirectories(pluginsDir());
        for (String name : parts.keySet()) {
            if (Files.isDirectory(dir.resolve(name))) throw invalid();
        }

        List<Path> older = new ArrayList<>();
        for (Path jar : jars()) {
            if (parts.containsKey(jar.getFileName().toString())) continue;
            Description other = read(jar);
            if (other != null && names.contains(other.name().toLowerCase(Locale.ROOT))) older.add(jar);
        }

        // 稼働中のサーバーが開いている jar を書き換えないよう、名前の付け替えで置く
        for (Map.Entry<String, Path> entry : parts.entrySet()) {
            Files.move(entry.getValue(), dir.resolve(entry.getKey()), StandardCopyOption.REPLACE_EXISTING);
        }
        for (Path jar : older) Files.deleteIfExists(jar);
    }

    /**
     * WorldTaskRunner.start の中で、直下の jar を sources とそっくり入れ替える（前のバージョンに戻すとき）。
     * 設定やデータのフォルダには触らない
     */
    void replaceJarsWithinTask(List<Path> sources) throws IOException {
        Path dir = Files.createDirectories(pluginsDir());
        rememberLoaded(state());
        for (Path jar : jars()) Files.delete(jar);
        for (Path source : sources) {
            Files.copy(source, dir.resolve(source.getFileName().toString()), StandardCopyOption.COPY_ATTRIBUTES);
        }
    }

    /** plugin.yml の名前。読めなければ null */
    String nameOf(Path jar) {
        Description description = read(jar);
        return description == null ? null : description.name();
    }

    /** @param withData plugins/プラグイン名 のフォルダ（設定やデータ）も消す。稼働中は書き戻されるため停止中のみ */
    public void delete(String file, boolean withData) throws IOException {
        runner.runExclusively(() -> {
            Path jar = find(file);
            Path data = null;
            if (withData) {
                if (!server.getDetailedStatus().equals("OFFLINE") || server.isServerRunning()) {
                    throw new WorldTaskException(WorldErrorCode.PLUGIN_IN_USE, "サーバーの停止中のみ、データも削除できます");
                }
                Description description = read(jar);
                if (description == null) throw invalid();
                data = dataFolderOf(description.name());
            }

            rememberLoaded(state());
            Files.delete(jar);
            if (data != null && Files.isDirectory(data, LinkOption.NOFOLLOW_LINKS)) {
                FileSystemUtils.deleteRecursively(data);
            }
            return null;
        });
    }

    /** 一覧にあるものだけを対象にし、ほかのファイルを指せないようにする */
    public Path find(String file) throws IOException {
        return jars().stream()
                .filter(path -> path.getFileName().toString().equals(file))
                .findFirst().orElseThrow(() -> new NoSuchFileException(file));
    }

    /** 入っているプラグインの名前。読み取れない jar は含まない */
    Set<String> installedNames() throws IOException {
        Set<String> names = new HashSet<>();
        for (Path jar : jars()) {
            Description description = read(jar);
            if (description != null) names.add(description.name());
        }
        return names;
    }

    private Path pluginsDir() {
        return worldLocator.dataDir().resolve(FOLDER);
    }

    private Path dataFolderOf(String pluginName) {
        Path dir = pluginsDir();
        Path folder = dir.resolve(pluginName).normalize();
        if (!dir.equals(folder.getParent())) throw invalid();
        return folder;
    }

    /**
     * 起動した後の最初の呼び出しで、その時点の状態を起動時のものとして覚える。
     * この画面以外で置き換えたものは、起動から呼び出しまでの間だと見分けられない。
     *
     * @return 動いていなければ null
     */
    private synchronized Map<String, String> rememberLoaded(Map<String, String> current) {
        long pid = server.runningProcessId();
        if (pid < 0) {
            loadedBy = -1;
            return null;
        }
        if (pid != loadedBy) {
            loadedBy = pid;
            loaded = current;
        }
        return loaded;
    }

    /** 置き換えられたことを見分けるため、大きさと更新日時を並べたもの */
    private Map<String, String> state() throws IOException {
        Map<String, String> state = new HashMap<>();
        for (Path jar : jars()) {
            state.put(jar.getFileName().toString(), Files.size(jar) + ":" + Files.getLastModifiedTime(jar).toMillis());
        }
        return state;
    }

    /** サーバーが読み込む、直下の jar だけを名前の順に返す */
    List<Path> jars() throws IOException {
        Path dir = pluginsDir();
        if (!Files.isDirectory(dir)) return List.of();

        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(path -> Files.isRegularFile(path)
                            && path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
                    .toList();
        }
    }

    /** 壊れたものも一覧には出せるよう、読めなければ null を返す */
    private static Description read(Path jar) {
        try (ZipFile zip = WorldArchive.open(jar)) {
            return describe(zip);
        } catch (IOException e) {
            return null;
        }
    }

    /** Paper は paper-plugin.yml があればそちらを使う */
    static Description describe(ZipFile zip) throws IOException {
        boolean paper = zip.getEntry("paper-plugin.yml") != null;
        ZipEntry entry = zip.getEntry(paper ? "paper-plugin.yml" : "plugin.yml");
        if (entry == null || entry.isDirectory()) return null;

        byte[] bytes;
        try (InputStream in = zip.getInputStream(entry)) {
            bytes = in.readNBytes(MAX_DESCRIPTION_BYTES + 1);
        }
        if (bytes.length > MAX_DESCRIPTION_BYTES) return null;

        Object loaded;
        try {
            // 任意のクラスを作らせないよう、標準の型だけを読む
            loaded = new Yaml(new SafeConstructor(new LoaderOptions())).load(new String(bytes, StandardCharsets.UTF_8));
        } catch (YAMLException e) {
            return null;
        }
        if (!(loaded instanceof Map<?, ?> yaml) || yaml.get("name") == null) return null;

        // サーバーと同じく空白は _ として扱う
        String name = String.valueOf(yaml.get("name")).replace(' ', '_');
        if (!PLUGIN_NAME.matcher(name).matches() || name.chars().allMatch(c -> c == '.')) return null;

        List<String> authors = new ArrayList<>(strings(yaml.get("author")));
        authors.addAll(strings(yaml.get("authors")));
        List<String> depends = paper ? paperDepends(yaml.get("dependencies")) : strings(yaml.get("depend"));
        return new Description(name, text(yaml.get("version")), text(yaml.get("description")),
                List.copyOf(authors), depends, strings(yaml.get("provides")));
    }

    /** dependencies.server の、required が false でないもの（古い形式のリストにも対応する） */
    private static List<String> paperDepends(Object dependencies) {
        List<String> names = new ArrayList<>();
        if (dependencies instanceof Map<?, ?> map && map.get("server") instanceof Map<?, ?> server) {
            server.forEach((name, options) -> {
                boolean required = !(options instanceof Map<?, ?> o) || !Boolean.FALSE.equals(o.get("required"));
                if (required) names.add(String.valueOf(name));
            });
        } else if (dependencies instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> o && o.get("name") != null && !Boolean.FALSE.equals(o.get("required"))) {
                    names.add(String.valueOf(o.get("name")));
                }
            }
        }
        return List.copyOf(names);
    }

    private static List<String> strings(Object value) {
        if (value instanceof List<?> list) return list.stream().filter(Objects::nonNull).map(String::valueOf).toList();
        return value == null ? List.of() : List.of(String.valueOf(value));
    }

    private static String text(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private void requireSupported() {
        if (!isSupported()) {
            throw new WorldTaskException(WorldErrorCode.PLUGINS_UNSUPPORTED, "Paper 系のサーバーではないため、プラグインを使えません");
        }
    }

    /** 名前だけを受け付け、ほかの場所を指せないようにする */
    private static void requireJarName(String name) {
        if (!name.toLowerCase(Locale.ROOT).endsWith(".jar") || !SAFE_FILE.matcher(name).matches()) throw invalid();
    }

    private static WorldTaskException invalid() {
        return new WorldTaskException(WorldErrorCode.INVALID_PLUGIN, "プラグインとして読み込めません");
    }
}
