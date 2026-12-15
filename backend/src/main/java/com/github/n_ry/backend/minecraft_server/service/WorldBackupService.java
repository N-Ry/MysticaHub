package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldBackup;
import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.dto.WorldOperation;
import com.github.n_ry.backend.minecraft_server.dto.WorldBackup.Type;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** ワールドのバックアップと復元。データパックは別に管理するため含めない。一覧はファイル名から組み立て、DB は使わない */
@Service
public class WorldBackupService {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldBackupService.class);

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter
            .ofPattern("uuuuMMdd'T'HHmmssSSSX")
            .withZone(ZoneOffset.UTC);
    private static final Pattern FILE_NAME = Pattern.compile("(\\d{8}T\\d{9}Z)_(MANUAL|AUTO|BEFORE_RESTORE|BEFORE_OVERRIDE)\\.zip");
    private static final String PARTIAL_SUFFIX = ".part";

    // 復元の作業用。入れ替えを改名だけで済ませるため、ワールドと同じ場所に置く
    private static final String INCOMING_DIR = ".restore-new";
    private static final String OUTGOING_DIR = ".restore-old";

    private static final int KEEP_BEFORE_RESTORE = 3;

    private final WorldTaskRunner runner;
    private final MinecraftServerService server;
    private final WorldLocator worldLocator;
    private final Path backupDir;
    private final int keepAuto;

    public WorldBackupService(
            WorldTaskRunner runner,
            MinecraftServerService server,
            WorldLocator worldLocator,
            @Value("${minecraft.backup.path}") String backupPath,
            @Value("${minecraft.backup.keep-auto}") int keepAuto
    ) {
        this.runner = runner;
        this.server = server;
        this.worldLocator = worldLocator;
        this.backupDir = Path.of(backupPath).toAbsolutePath().normalize();
        this.keepAuto = keepAuto;
    }

    /** 新しい順 */
    public List<WorldBackup> list() throws IOException {
        if (!Files.isDirectory(backupDir)) return List.of();

        try (Stream<Path> files = Files.list(backupDir)) {
            return files.map(this::toBackup)
                    .flatMap(Optional::stream)
                    .sorted(Comparator.comparing(WorldBackup::createdAt).reversed())
                    .toList();
        }
    }

    public void startBackup(Type type) {
        runner.start(WorldOperation.BACKUP, () -> createBackup(type));
    }

    public void startRestore(String name) throws IOException {
        Path file = getFile(name);
        runner.start(WorldOperation.RESTORE, () -> restore(file));
    }

    public void delete(String name) throws IOException {
        Path file = getFile(name);

        // 復元中のファイルを消さないよう、他の処理中は受け付けない
        runner.runExclusively(() -> Files.deleteIfExists(file));
    }

    @Scheduled(cron = "${minecraft.backup.cron}", zone = "Asia/Tokyo")
    void scheduledBackup() {
        try {
            if (hasChangedSinceLastBackup()) {
                startBackup(Type.AUTO);
            }
        } catch (Exception e) {
            LOGGER.warn("自動バックアップを開始できませんでした", e);
        }
    }

    /** 入れ替えの途中で落ちていた場合に、元のワールドへ戻す */
    @PostConstruct
    void recoverInterruptedRestore() {
        try {
            Path world = worldLocator.worldDir();
            Path outgoing = worldLocator.dataDir().resolve(OUTGOING_DIR);

            if (Files.exists(outgoing) && !Files.exists(world)) {
                Files.move(outgoing, world);
                LOGGER.warn("中断された復元を取り消し、元のワールドに戻しました");
            }
        } catch (IOException e) {
            LOGGER.error("中断された復元を元に戻せませんでした", e);
        }
    }

    // ===== 実行 =====

    private String createBackup(Type type) throws Exception {
        runner.log("バックアップを開始しました。");
        runner.whileSavingPaused(() -> writeZip(type));

        String name = publish(type);
        prune(Type.AUTO, keepAuto);
        prune(Type.BEFORE_RESTORE, KEEP_BEFORE_RESTORE);
        runner.log("バックアップが完了しました。");
        return name;
    }

    private void restore(Path file) throws Exception {
        replaceWorld("ワールドを復元する", Type.BEFORE_RESTORE, target -> unzip(file, target));
        runner.log("ワールドを復元しました。");
    }

    /** ワールド全体を入れ替える処理のうち、目的ごとに違う部分 */
    public interface Replacement {
        /** 新しいワールドを置く。サーバーはまだ動いている */
        void extract(Path target) throws IOException;

        /** サーバーが止まった後、入れ替える直前に手を加える */
        default void finish(Path target, Path currentWorld) throws IOException {}

        /** 入れ替えた直後に呼ばれる。ここで失敗すると、元のワールドに戻る */
        default void onReplaced(String backupName) {}
    }

    /**
     * サーバーを止め、今のワールドをバックアップしてから丸ごと入れ替える。WorldTaskRunner.start の中で使う。
     * バックアップを含め、途中で失敗した場合は元のワールドのままになる。
     */
    public void replaceWorld(String reason, Type backupType, Replacement replacement) throws Exception {
        Path world = worldLocator.worldDir();
        Path incoming = worldLocator.dataDir().resolve(INCOMING_DIR);
        Path outgoing = worldLocator.dataDir().resolve(OUTGOING_DIR);

        try {
            // 壊れたデータで止めてしまわないよう、展開まで済ませてからサーバーを止める
            FileSystemUtils.deleteRecursively(incoming);
            replacement.extract(incoming);

            runner.whileStopped(reason, () -> {
                String backupName = Files.exists(world) ? createBackup(backupType) : null;
                replacement.finish(incoming, world);
                if (Files.exists(world)) DatapackService.carryOver(world, incoming);
                swap(world, incoming, outgoing, () -> replacement.onReplaced(backupName));
            });
        } finally {
            FileSystemUtils.deleteRecursively(incoming);
        }
    }

    private void swap(Path world, Path incoming, Path outgoing, Runnable onReplaced) throws IOException {
        boolean hadWorld = Files.exists(world);

        if (hadWorld) {
            FileSystemUtils.deleteRecursively(outgoing);
            Files.move(world, outgoing);
        }
        try {
            Files.move(incoming, world);
            onReplaced.run();
        } catch (IOException | RuntimeException e) {
            if (Files.exists(world)) Files.move(world, incoming);
            if (hadWorld) Files.move(outgoing, world);
            throw e;
        }

        try {
            FileSystemUtils.deleteRecursively(outgoing);
        } catch (IOException e) {
            LOGGER.warn("古いワールドを片付けられませんでした: {}", outgoing, e);
        }
    }

    // ===== ファイル操作 =====

    private void writeZip(Type type) throws IOException {
        Path world = worldLocator.worldDir();
        if (!Files.isRegularFile(world.resolve("level.dat"))) {
            throw new WorldTaskException(WorldErrorCode.WORLD_NOT_FOUND, "ワールドが見つかりません");
        }

        Files.createDirectories(backupDir);
        Path partial = partialFile(type);
        Files.deleteIfExists(partial);

        List<Path> files;
        try (Stream<Path> walk = Files.walk(world)) {
            files = walk.filter(Files::isRegularFile)
                    .filter(path -> !path.getFileName().toString().equals("session.lock"))
                    .filter(path -> !path.startsWith(world.resolve(DatapackService.FOLDER)))
                    .toList();
        }
        WorldTaskRunner.requireSpace(backupDir, totalSize(files));

        try (ZipOutputStream zip = new ZipOutputStream(Files.newOutputStream(partial))) {
            zip.setLevel(Deflater.BEST_SPEED); // 地形は圧縮済みで、上げても小さくならない
            for (Path path : files) {
                addEntry(zip, world, path);
            }
        } catch (IOException e) {
            Files.deleteIfExists(partial);
            throw e;
        }
    }

    private static void addEntry(ZipOutputStream zip, Path world, Path path) throws IOException {
        try (InputStream in = Files.newInputStream(path)) {
            ZipEntry entry = new ZipEntry(world.relativize(path).toString().replace('\\', '/'));
            entry.setLastModifiedTime(Files.getLastModifiedTime(path));
            zip.putNextEntry(entry);
            in.transferTo(zip);
            zip.closeEntry();
        } catch (NoSuchFileException e) {
            // プレイヤーデータの一時ファイルは、一覧を取った後に消えることがある
            if (!path.getFileName().toString().endsWith(".tmp")) throw e;
        }
    }

    /** 書き終えたファイルだけを一覧に出すため、最後に正式な名前へ変える */
    private String publish(Type type) throws IOException {
        if (type == Type.BEFORE_OVERRIDE) {
            // 元に戻す唯一の手段になるため、読めることまで確かめる
            try (ZipFile zip = WorldArchive.open(partialFile(type))) {
                WorldArchive.verify(zip);
            }
        }
        Path target = backupDir.resolve(TIMESTAMP.format(Instant.now()) + "_" + type + ".zip");
        Files.move(partialFile(type), target, StandardCopyOption.ATOMIC_MOVE);
        return target.getFileName().toString();
    }

    private Path partialFile(Type type) {
        return backupDir.resolve(type + PARTIAL_SUFFIX);
    }

    private void unzip(Path file, Path target) throws IOException {
        try (ZipFile zip = WorldArchive.open(file)) {
            if (zip.getEntry("level.dat") == null) throw new ZipException("level.dat がありません");
            WorldArchive.extract(zip, target, name -> name);
        } catch (ZipException e) {
            throw new WorldTaskException(WorldErrorCode.BROKEN_BACKUP, "バックアップを読み込めません: " + e.getMessage());
        }
    }

    private static long totalSize(List<Path> files) {
        return files.stream().mapToLong(path -> path.toFile().length()).sum();
    }

    /** 誰も遊んでいない日に、同じ内容で古い世代を押し出さないようにする */
    private boolean hasChangedSinceLastBackup() throws IOException {
        List<WorldBackup> backups = list();
        Path world = worldLocator.worldDir();

        if (!Files.exists(world)) return false;
        if (backups.isEmpty() || !server.getDetailedStatus().equals("OFFLINE")) return true;

        long lastBackup = backups.getFirst().createdAt().toEpochMilli();
        try (Stream<Path> walk = Files.walk(world)) {
            return walk.filter(Files::isRegularFile)
                    .filter(path -> !path.startsWith(world.resolve(DatapackService.FOLDER)))
                    .anyMatch(path -> path.toFile().lastModified() > lastBackup);
        }
    }

    private void prune(Type type, int keep) throws IOException {
        List<WorldBackup> old = list().stream().filter(backup -> backup.type() == type).skip(keep).toList();

        for (WorldBackup backup : old) {
            Files.deleteIfExists(backupDir.resolve(backup.name()));
        }
    }

    public Path getFile(String name) throws IOException {
        // 一覧と同じ形式の名前だけを受け付け、他のファイルを指せないようにする
        Path file = backupDir.resolve(FILE_NAME.matcher(name).matches() ? name : "invalid");
        if (!Files.isRegularFile(file)) throw new NoSuchFileException(name);
        return file;
    }

    private Optional<WorldBackup> toBackup(Path file) {
        String name = file.getFileName().toString();
        Matcher matcher = FILE_NAME.matcher(name);
        if (!matcher.matches()) return Optional.empty();

        Instant createdAt = TIMESTAMP.parse(matcher.group(1), Instant::from);
        return Optional.of(new WorldBackup(name, Type.valueOf(matcher.group(2)), createdAt, file.toFile().length()));
    }
}
