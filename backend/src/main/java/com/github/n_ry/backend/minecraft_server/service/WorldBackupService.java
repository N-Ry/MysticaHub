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
import java.util.Enumeration;
import java.util.List;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.CRC32;
import java.util.zip.CheckedInputStream;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** ワールドのバックアップと復元。一覧はファイル名から組み立て、DB は使わない */
@Service
public class WorldBackupService {
    private static final Logger LOGGER = LoggerFactory.getLogger(WorldBackupService.class);

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter
            .ofPattern("uuuuMMdd'T'HHmmssSSSX")
            .withZone(ZoneOffset.UTC);
    private static final Pattern FILE_NAME = Pattern.compile("(\\d{8}T\\d{9}Z)_(MANUAL|AUTO|BEFORE_RESTORE)\\.zip");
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
        Path file = find(name);
        runner.start(WorldOperation.RESTORE, () -> restore(file));
    }

    public void delete(String name) throws IOException {
        Path file = find(name);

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

    private void createBackup(Type type) throws Exception {
        runner.log("バックアップを開始しました。");
        runner.whileSavingPaused(() -> writeZip(type));

        publish(type);
        prune(Type.AUTO, keepAuto);
        prune(Type.BEFORE_RESTORE, KEEP_BEFORE_RESTORE);
        runner.log("バックアップが完了しました。");
    }

    private void restore(Path file) throws Exception {
        Path world = worldLocator.worldDir();
        Path incoming = worldLocator.dataDir().resolve(INCOMING_DIR);
        Path outgoing = worldLocator.dataDir().resolve(OUTGOING_DIR);

        try {
            // 壊れたバックアップで止めてしまわないよう、展開まで済ませてからサーバーを止める
            FileSystemUtils.deleteRecursively(incoming);
            unzip(file, incoming);

            runner.whileStopped("ワールドを復元する", () -> {
                if (Files.exists(world)) createBackup(Type.BEFORE_RESTORE);
                swap(world, incoming, outgoing);
                runner.log("ワールドを復元しました。");
            });
        } finally {
            FileSystemUtils.deleteRecursively(incoming);
        }
    }

    private void swap(Path world, Path incoming, Path outgoing) throws IOException {
        boolean hadWorld = Files.exists(world);

        if (hadWorld) {
            FileSystemUtils.deleteRecursively(outgoing);
            Files.move(world, outgoing);
        }
        try {
            Files.move(incoming, world);
        } catch (IOException e) {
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
    private void publish(Type type) throws IOException {
        Path target = backupDir.resolve(TIMESTAMP.format(Instant.now()) + "_" + type + ".zip");
        Files.move(partialFile(type), target, StandardCopyOption.ATOMIC_MOVE);
    }

    private Path partialFile(Type type) {
        return backupDir.resolve(type + PARTIAL_SUFFIX);
    }

    private void unzip(Path file, Path target) throws IOException {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            if (zip.getEntry("level.dat") == null) {
                throw new WorldTaskException(WorldErrorCode.BROKEN_BACKUP, "level.dat がありません");
            }
            Files.createDirectories(target);
            WorldTaskRunner.requireSpace(target, zip.stream().mapToLong(entry -> Math.max(entry.getSize(), 0)).sum());

            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                Path path = target.resolve(entry.getName()).normalize();

                if (!path.startsWith(target)) {
                    throw new WorldTaskException(WorldErrorCode.BROKEN_BACKUP, "不正なパスを含んでいます");
                }
                if (entry.isDirectory()) continue;

                Files.createDirectories(path.getParent());
                CRC32 crc = new CRC32(); // ZipFile は CRC を検証しないため、自分で確かめる
                try (InputStream in = new CheckedInputStream(zip.getInputStream(entry), crc)) {
                    Files.copy(in, path);
                }
                if (crc.getValue() != entry.getCrc()) {
                    throw new WorldTaskException(WorldErrorCode.BROKEN_BACKUP, "内容が壊れています: " + entry.getName());
                }
            }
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
            return walk.filter(Files::isRegularFile).anyMatch(path -> path.toFile().lastModified() > lastBackup);
        }
    }

    private void prune(Type type, int keep) throws IOException {
        List<WorldBackup> old = list().stream().filter(backup -> backup.type() == type).skip(keep).toList();

        for (WorldBackup backup : old) {
            Files.deleteIfExists(backupDir.resolve(backup.name()));
        }
    }

    private Path find(String name) throws IOException {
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
