package com.github.n_ry.backend.minecraft_server.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/**
 * Minecraft の本体（Leaf の jar）を置く場所。どれを使うかと、切り替えの履歴もここに残す。
 * 前のバージョンに戻すときに要るため、使っていない jar も消すまで残す
 */
@Component
public class ServerJarStore {
    private static final Logger LOGGER = LoggerFactory.getLogger(ServerJarStore.class);

    private static final String CURRENT_FILE = "current";
    private static final String HISTORY_FILE = "history.json";
    /** 切り替える前のプラグインの jar。前のバージョンに戻すときに使う */
    private static final String ROLLBACK_DIR = ".rollback";
    /** パスの区切りなどを含まない、jar の名前 */
    private static final Pattern JAR_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+-]{0,127}\\.jar");
    private static final int MAX_VERSION_JSON_BYTES = 64 * 1024;

    private final Path dir;
    private final String legacyJar;
    private final ObjectMapper mapper;
    /** jar の「名前:大きさ:更新日時」ごとの中身の情報。大きな jar を毎回開き直さないため */
    private final Map<String, JarInfo> infoCache = new ConcurrentHashMap<>();

    public ServerJarStore(@Value("${minecraft.servers.path}") String path,
                          @Value("${minecraft.server.path:}") String legacyJar,
                          ObjectMapper mapper) {
        this.dir = Path.of(path).toAbsolutePath().normalize();
        this.legacyJar = legacyJar;
        this.mapper = mapper;
    }

    /**
     * jar の中の version.json から読み取った内容
     *
     * @param minecraftVersion 「26.3」のような Minecraft のバージョン
     * @param worldVersion     ワールドのデータの版（level.dat の DataVersion と比べる）
     * @param javaVersion      動かすのに要る Java のバージョン
     */
    public record JarInfo(String minecraftVersion, int worldVersion, int javaVersion, String sha256) {}

    /**
     * @param from         切り替える前の jar
     * @param to           切り替えた後の jar
     * @param backup       切り替える直前のワールドのバックアップ
     * @param rollbackId   切り替える前のプラグインの jar を残したフォルダ
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Switch(String from, String to, String backup, @JsonProperty("rollbackId") String rollbackId,
                         Instant at) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record VersionJson(String id, @JsonProperty("world_version") Integer worldVersion,
                               @JsonProperty("java_version") Integer javaVersion) {}

    /** 前は 1 つの jar を直接指定していたため、まだ何も無ければそれを取り込む */
    @PostConstruct
    void importLegacyJar() {
        try {
            if (Files.exists(dir.resolve(CURRENT_FILE))) return;
            Files.createDirectories(dir);

            List<Path> jars = jars();
            if (jars.isEmpty() && !legacyJar.isBlank() && Files.isRegularFile(Path.of(legacyJar))) {
                Path copied = dir.resolve("imported.jar");
                Files.copy(Path.of(legacyJar), copied);
                jars = List.of(copied);
            }
            // どれを使っていたか分からない場合は選ばない（画面から選び直してもらう）
            if (jars.size() == 1) {
                setCurrent(jars.getFirst().getFileName().toString());
                LOGGER.info("Minecraft の本体として {} を使います", jars.getFirst().getFileName());
            }
        } catch (IOException e) {
            LOGGER.error("Minecraft の本体を取り込めませんでした", e);
        }
    }

    public Path dir() {
        return dir;
    }

    /** 起動に使う jar。選ばれていなければ null */
    public Path current() {
        String name = currentName();
        if (name == null) return null;
        Path jar = dir.resolve(name);
        return Files.isRegularFile(jar) ? jar : null;
    }

    /** 今の本体が扱うデータの版。選ばれていないか、読めなければ null */
    public Integer currentWorldVersion() {
        Path jar = current();
        JarInfo info = jar == null ? null : info(jar);
        return info == null ? null : info.worldVersion();
    }

    public String currentName() {
        try {
            String name = Files.readString(dir.resolve(CURRENT_FILE), StandardCharsets.UTF_8).strip();
            return JAR_NAME.matcher(name).matches() ? name : null;
        } catch (IOException e) {
            return null;
        }
    }

    /** 書きかけの状態を読まれないよう、別のファイルに書いてから置き換える */
    public void setCurrent(String name) throws IOException {
        requireName(name);
        writeAtomically(CURRENT_FILE, name);
    }

    /** 名前の順 */
    public List<Path> jars() throws IOException {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(path -> Files.isRegularFile(path)
                            && JAR_NAME.matcher(path.getFileName().toString()).matches())
                    .sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
                    .toList();
        }
    }

    /** 一覧にあるものだけを対象にし、ほかのファイルを指せないようにする */
    public Path find(String name) throws IOException {
        return jars().stream()
                .filter(path -> path.getFileName().toString().equals(name))
                .findFirst().orElseThrow(() -> new NoSuchFileException(name));
    }

    /** 書き終えるまで一覧に出ないよう、隠しファイルとして作る */
    public Path createPart() throws IOException {
        Files.createDirectories(dir);
        return Files.createTempFile(dir, ".leaf", ".part");
    }

    /** 確かめ終えた一時ファイルを、正式な名前で置く */
    public Path publish(Path part, String name) throws IOException {
        requireName(name);
        Path target = dir.resolve(name);
        Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);
        return target;
    }

    /** 読めなければ null（一覧には出せるようにする） */
    public JarInfo info(Path jar) {
        try {
            String key = jar.getFileName() + ":" + Files.size(jar) + ":" + Files.getLastModifiedTime(jar).toMillis();
            JarInfo cached = infoCache.get(key);
            if (cached != null) return cached;
            JarInfo info = readInfo(jar);
            if (info != null) infoCache.put(key, info);
            return info;
        } catch (IOException e) {
            return null;
        }
    }

    /** 読めない、または Minecraft の本体でなければ null */
    JarInfo readInfo(Path jar) throws IOException {
        VersionJson json;
        try (ZipFile zip = WorldArchive.open(jar)) {
            ZipEntry entry = zip.getEntry("version.json");
            if (entry == null || entry.isDirectory()) return null;
            byte[] bytes;
            try (InputStream in = zip.getInputStream(entry)) {
                bytes = in.readNBytes(MAX_VERSION_JSON_BYTES + 1);
            }
            if (bytes.length > MAX_VERSION_JSON_BYTES) return null;
            json = mapper.readValue(bytes, VersionJson.class);
        } catch (ZipException | JacksonException e) {
            return null;
        }
        if (json == null || json.id() == null || json.worldVersion() == null || json.javaVersion() == null) return null;
        return new JarInfo(json.id(), json.worldVersion(), json.javaVersion(), sha256(jar));
    }

    public void delete(String name) throws IOException {
        Files.delete(find(name));
    }

    // ===== 切り替えの履歴 =====

    /** 古い順 */
    public List<Switch> history() {
        try {
            byte[] bytes = Files.readAllBytes(dir.resolve(HISTORY_FILE));
            List<Switch> history = mapper.readValue(bytes, new TypeReference<>() {});
            return history == null ? List.of() : history;
        } catch (NoSuchFileException e) {
            return List.of();
        } catch (IOException | JacksonException e) {
            LOGGER.warn("切り替えの履歴を読めませんでした", e);
            return List.of();
        }
    }

    public Switch lastSwitch() {
        List<Switch> history = history();
        return history.isEmpty() ? null : history.getLast();
    }

    public void addSwitch(Switch entry) throws IOException {
        List<Switch> history = new ArrayList<>(history());
        history.add(entry);
        writeAtomically(HISTORY_FILE, mapper.writeValueAsString(history));
    }

    /** 前のバージョンに戻したら、その切り替えを履歴から外す */
    public void removeLastSwitch() throws IOException {
        List<Switch> history = new ArrayList<>(history());
        if (history.isEmpty()) return;
        Switch removed = history.removeLast();
        writeAtomically(HISTORY_FILE, mapper.writeValueAsString(history));
        deleteRollback(removed.rollbackId());
    }

    // ===== 切り替える前のプラグイン =====

    /** プラグインの jar を写して残す。設定やデータのフォルダは大きくなりうるため残さない */
    public String savePlugins(List<Path> pluginJars) throws IOException {
        String id = Long.toString(Instant.now().toEpochMilli());
        Path target = Files.createDirectories(dir.resolve(ROLLBACK_DIR).resolve(id));
        for (Path jar : pluginJars) {
            Files.copy(jar, target.resolve(jar.getFileName()), StandardCopyOption.COPY_ATTRIBUTES);
        }
        return id;
    }

    /** 残したフォルダがあるか。無いのに戻すと、プラグインがすべて消えてしまう */
    public boolean hasSavedPlugins(String id) {
        Path folder = rollbackDir(id);
        return folder != null && Files.isDirectory(folder);
    }

    /** 切り替えに失敗したときに、残したものを捨てる */
    public void discardPlugins(String id) {
        deleteRollback(id);
    }

    public List<Path> savedPlugins(String id) throws IOException {
        Path folder = rollbackDir(id);
        if (folder == null || !Files.isDirectory(folder)) return List.of();
        try (Stream<Path> files = Files.list(folder)) {
            return files.filter(path -> path.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".jar")).toList();
        }
    }

    private void deleteRollback(String id) {
        Path folder = rollbackDir(id);
        if (folder == null) return;
        try {
            FileSystemUtils.deleteRecursively(folder);
        } catch (IOException e) {
            LOGGER.warn("切り替える前のプラグインを片付けられませんでした: {}", id, e);
        }
    }

    private Path rollbackDir(String id) {
        if (id == null || !id.matches("\\d{1,20}")) return null;
        return dir.resolve(ROLLBACK_DIR).resolve(id);
    }

    private void writeAtomically(String file, String content) throws IOException {
        Files.createDirectories(dir);
        Path temp = Files.createTempFile(dir, "." + file, ".part");
        try {
            Files.writeString(temp, content, StandardCharsets.UTF_8);
            Files.move(temp, dir.resolve(file), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static void requireName(String name) {
        if (name == null || !JAR_NAME.matcher(name).matches()) {
            throw new WorldTaskException(WorldErrorCode.INVALID_SERVER_JAR, "jar の名前が不正です");
        }
    }

    static String sha256(Path file) throws IOException {
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        try (InputStream in = Files.newInputStream(file)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) digest.update(buffer, 0, read);
        }
        return HexFormat.of().formatHex(digest.digest());
    }
}
