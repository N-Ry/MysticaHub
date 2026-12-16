package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.DatapackOverview.Datapack;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** ワールドのデータパック。ワールド全体の上書きやバックアップとは別に、1 つずつ管理する */
@Service
public class DatapackService {
    private static final Logger LOGGER = LoggerFactory.getLogger(DatapackService.class);

    /** パスの区切り、コマンドの引用符・改行、URL で送れない文字を含まない名前 */
    private static final Pattern SAFE_NAME = Pattern.compile("[^/\\\\:*?\"<>|%;\\p{Cntrl}]+");

    static final String FOLDER = "datapacks";

    private final WorldLocator worldLocator;
    private final WorldTaskRunner runner;
    private final MinecraftServerService server;

    public DatapackService(WorldLocator worldLocator, WorldTaskRunner runner, MinecraftServerService server) {
        this.worldLocator = worldLocator;
        this.runner = runner;
        this.server = server;
    }

    public List<Datapack> list() throws IOException {
        DatapackSettings settings = readSettings();
        return packs().stream().map(pack -> pack.getFileName().toString())
                .map(name -> new Datapack(name, settings.isEnabled(name)))
                .toList();
    }

    /** 追加したものは有効にする。同じ名前のものは置き換え、有効・無効はそのままにする。バックアップや復元と重ならないときだけ受け付ける */
    public void add(MultipartFile file) throws IOException {
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename();
        // 名前だけを受け付け、ほかの場所を指せないようにする
        if (!name.toLowerCase(Locale.ROOT).endsWith(".zip") || !SAFE_NAME.matcher(name).matches()) {
            throw invalid();
        }

        // 書きかけのものをサーバーに読まれないよう、確かめてから置く
        Path part = Files.createTempFile(worldLocator.dataDir(), ".datapack", ".part");
        try {
            file.transferTo(part);
            requireDatapack(part);
            runner.runExclusively(() -> {
                Path world = worldLocator.worldDir();
                if (!Files.isDirectory(world)) {
                    throw new WorldTaskException(WorldErrorCode.WORLD_NOT_FOUND, "ワールドが見つかりません");
                }
                Path target = Files.createDirectories(world.resolve(FOLDER)).resolve(name);
                if (Files.isDirectory(target)) throw invalid();
                boolean isNew = !Files.exists(target);
                boolean enabled = isNew || readSettings().isEnabled(name);

                // 有効なまま置き換えても読み直されないため、一度無効にする
                if (isOnline() && !isNew && enabled) switchOnline(name, false);
                Files.move(part, target, StandardCopyOption.REPLACE_EXISTING);

                if (isOnline() && enabled) {
                    switchOnline(name, true);
                } else if (isNew && !readSettings().isEnabled(name)) {
                    switchOffline(name, true); // 以前に消した同じ名前のものの設定が残っている
                }
                return null;
            });
        } finally {
            Files.deleteIfExists(part);
        }
    }

    public void delete(String name) throws IOException {
        runner.runExclusively(() -> {
            Path pack = find(name);
            if (isOnline()) {
                switchOnline(name, false);
            }
            FileSystemUtils.deleteRecursively(pack);
            return null;
        });
    }

    /** 稼働中はコマンドで、停止中は level.dat を書き換えて切り替える */
    public void setEnabled(String name, boolean enabled) throws IOException {
        runner.runExclusively(() -> {
            find(name);
            if (isOnline()) {
                switchOnline(name, enabled);
            } else {
                switchOffline(name, enabled);
            }
            return null;
        });
    }

    private boolean isOnline() {
        return server.getDetailedStatus().equals("ONLINE");
    }

    private void switchOffline(String name, boolean enabled) throws IOException {
        // 動いているサーバーがあると、終了時の保存で元に戻ってしまう
        if (!server.getDetailedStatus().equals("OFFLINE") || server.isServerRunning()) throw WorldTaskRunner.busy();

        Path world = worldLocator.worldDir();
        DatapackSettings.read(world).with(name, enabled).write(world);
    }

    /** 標準のサーバーと Paper 系のどちらにもあるコマンドだけを使う（reload は意味や名前が違う） */
    private void switchOnline(String name, boolean enabled) throws IOException {
        // 直接置かれたファイルの名前で、別のコマンドを実行できないようにする
        if (!SAFE_NAME.matcher(name).matches()) throw invalid();

        String id = DatapackSettings.idOf(name);
        server.sendCommand("datapack list"); // 置いたばかりのファイルを見つけさせる
        server.sendCommand("datapack " + (enabled ? "enable" : "disable") + " \"" + id + "\"");
        try {
            runner.whileSavingPaused(() -> {}); // 結果を確かめられるよう、level.dat に書き出させる
        } catch (IOException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException("データパックの設定を保存できませんでした", e);
        }
        if (DatapackSettings.read(worldLocator.worldDir()).enabled().contains(id) != enabled) {
            throw new WorldTaskException(WorldErrorCode.DATAPACK_NOT_SWITCHED, "データパックを切り替えられませんでした");
        }
    }

    /**
     * ワールドを入れ替えるときに、今のデータパックと有効・無効の設定を新しいワールドへ引き継ぐ。
     * 今の level.dat が壊れていても復元できるよう、設定だけの失敗では止めない。
     */
    static void carryOver(Path from, Path to) throws IOException {
        FileSystemUtils.deleteRecursively(to.resolve(FOLDER));
        if (Files.isDirectory(from.resolve(FOLDER))) {
            FileSystemUtils.copyRecursively(from.resolve(FOLDER), to.resolve(FOLDER));
        }
        try {
            DatapackSettings.read(to).withFilesOf(DatapackSettings.read(from)).write(to);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("データパックの有効・無効を引き継げませんでした", e);
        }
    }

    /** 読めなくても、一覧は表示できるようにする */
    private DatapackSettings readSettings() throws IOException {
        Path world = worldLocator.worldDir();
        try {
            return DatapackSettings.read(world);
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("データパックの有効・無効を読み取れませんでした", e);
            return new DatapackSettings(List.of(), List.of());
        }
    }

    /** フォルダのまま置かれたデータパックを、そのまま追加し直せる ZIP にする */
    public void writeZip(Path folder, OutputStream out) throws IOException {
        List<Path> files;
        try (Stream<Path> walk = Files.walk(folder)) {
            files = walk.filter(Files::isRegularFile).toList();
        }
        ZipOutputStream zip = new ZipOutputStream(out);
        for (Path file : files) {
            zip.putNextEntry(new ZipEntry(folder.relativize(file).toString().replace('\\', '/')));
            Files.copy(file, zip);
            zip.closeEntry();
        }
        zip.finish();
    }

    /** 一覧にあるものだけを対象にし、ほかのファイルを指せないようにする */
    public Path find(String name) throws IOException {
        return packs().stream()
                .filter(path -> path.getFileName().toString().equals(name))
                .findFirst().orElseThrow(() -> new NoSuchFileException(name));
    }

    /** サーバーが読み込む形のもの（ZIP か、pack.mcmeta のあるフォルダ）だけを、名前の順に返す */
    private List<Path> packs() throws IOException {
        Path dir = worldLocator.worldDir().resolve(FOLDER);
        if (!Files.isDirectory(dir)) return List.of();

        try (Stream<Path> files = Files.list(dir)) {
            return files.filter(path -> Files.isDirectory(path)
                            ? Files.isRegularFile(path.resolve("pack.mcmeta"))
                            : path.toString().toLowerCase(Locale.ROOT).endsWith(".zip"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString(), String.CASE_INSENSITIVE_ORDER))
                    .toList();
        }
    }

    /** 中身をさらにフォルダで包んでいると、サーバーが読み込めない */
    private static void requireDatapack(Path file) throws IOException {
        try (ZipFile zip = WorldArchive.open(file)) {
            if (zip.getEntry("pack.mcmeta") == null) throw invalid();
            WorldArchive.verify(zip);
        } catch (ZipException e) {
            throw invalid();
        }
    }

    private static WorldTaskException invalid() {
        return new WorldTaskException(WorldErrorCode.INVALID_DATAPACK, "データパックとして読み込めません");
    }
}
