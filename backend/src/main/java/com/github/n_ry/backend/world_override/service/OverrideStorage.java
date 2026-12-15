package com.github.n_ry.backend.world_override.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.channels.Channels;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/** 提案された ZIP の置き場。範囲の申請と同じフォルダの中に作る */
@Component
public class OverrideStorage {
    private final Path root;

    public OverrideStorage(@Value("${minecraft.changes.path}") String path) {
        this.root = Path.of(path).toAbsolutePath().normalize().resolve("override");
    }

    Path zip(long id) {
        return root.resolve(Long.toString(id)).resolve("world.zip");
    }

    void requireSpace(long size) throws IOException {
        Files.createDirectories(root);
        WorldTaskRunner.requireSpace(root, size);
    }

    /** 分割された ZIP の一部を受け取り、一時ファイルに置く */
    Path receive(long id, long maxSize, InputStream in) throws IOException {
        Files.createDirectories(zip(id).getParent());
        Path part = Files.createTempFile(zip(id).getParent(), "upload", ".part");

        try (OutputStream out = Files.newOutputStream(part)) {
            long remaining = maxSize;
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                remaining -= read;
                if (remaining < 0) throw incomplete();
                out.write(buffer, 0, read);
            }
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(part);
            throw e;
        }
        return part;
    }

    /** 受け取った一部を ZIP につなげる。途中で切れた場合に同じ位置から送り直せるよう、offset 以降は捨てる */
    void append(long id, long offset, Path part) throws IOException {
        try (FileChannel zip = FileChannel.open(zip(id), StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
            if (offset < 0 || offset > zip.size()) throw incomplete();
            zip.truncate(offset).position(offset);
            Files.copy(part, Channels.newOutputStream(zip));
        }
    }

    void requireComplete(long id, long size) throws IOException {
        if (!Files.exists(zip(id)) || Files.size(zip(id)) != size) throw incomplete();
    }

    void delete(long id) throws IOException {
        FileSystemUtils.deleteRecursively(zip(id).getParent());
    }

    private static WorldTaskException incomplete() {
        return new WorldTaskException(WorldErrorCode.BROKEN_WORLD, "ZIP を最後まで受け取れていません");
    }
}
