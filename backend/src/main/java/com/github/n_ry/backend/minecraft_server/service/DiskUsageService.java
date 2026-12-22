package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.DiskUsage;
import com.github.n_ry.backend.minecraft_server.dto.DiskUsage.Breakdown;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.FileStore;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/** サイドバーに出すディスクの使用状況。全体の容量は毎回、フォルダごとの内訳は定期的に測る */
@Service
public class DiskUsageService {
    private static final Logger LOGGER = LoggerFactory.getLogger(DiskUsageService.class);

    private final Path dataDir;
    private final Path serversDir;
    private final Path backupDir;
    private final Path changesDir;
    private final AtomicReference<Breakdown> breakdown = new AtomicReference<>();

    public DiskUsageService(WorldLocator locator,
                            @Value("${minecraft.servers.path}") String serversPath,
                            @Value("${minecraft.backup.path}") String backupPath,
                            @Value("${minecraft.changes.path}") String changesPath) {
        this.dataDir = locator.dataDir();
        this.serversDir = Path.of(serversPath).toAbsolutePath().normalize();
        this.backupDir = Path.of(backupPath).toAbsolutePath().normalize();
        this.changesDir = Path.of(changesPath).toAbsolutePath().normalize();
    }

    public DiskUsage usage() throws IOException {
        FileStore store = Files.getFileStore(existingAncestor(dataDir));
        long total = store.getTotalSpace();
        return new DiskUsage(total, total - store.getUsableSpace(), breakdown.get());
    }

    // ワールドは数十 GB になり得るので、要求のたびには辿らない
    @Scheduled(initialDelayString = "PT30S", fixedDelayString = "PT10M")
    public void refresh() {
        try {
            breakdown.set(new Breakdown(
                    sizeOf(dataDir) + sizeOf(serversDir),
                    sizeOf(backupDir),
                    sizeOf(changesDir),
                    Instant.now()));
        } catch (IOException | RuntimeException e) {
            LOGGER.warn("ディスクの内訳を測れませんでした", e);
        }
    }

    /**
     * ファイルのサイズの合計。中身は読まず、属性だけを見る。
     * 稼働中のサーバーがファイルを作り直すため、途中で消えたファイルは数えずに続ける
     */
    static long sizeOf(Path dir) throws IOException {
        if (!Files.isDirectory(dir)) return 0;
        AtomicLong total = new AtomicLong();
        Files.walkFileTree(dir, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                if (attrs.isRegularFile()) total.addAndGet(attrs.size());
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult visitFileFailed(Path file, IOException e) {
                return FileVisitResult.CONTINUE;
            }
        });
        return total.get();
    }

    // データのフォルダがまだ無い環境でも、置かれる予定のディスクを測る
    private static Path existingAncestor(Path path) {
        Path current = path;
        while (current != null && !Files.exists(current)) current = current.getParent();
        return current != null ? current : path;
    }
}
