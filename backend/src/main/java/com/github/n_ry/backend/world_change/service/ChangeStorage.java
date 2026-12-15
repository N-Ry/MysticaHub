package com.github.n_ry.backend.world_change.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import com.github.n_ry.backend.world_change.model.ChunkArea.Position;
import com.github.n_ry.backend.world_change.model.WorldChange.Dimension;
import com.github.n_ry.backend.world_change.region.RegionFile;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** 申請ごとのファイル置き場 */
@Component
public class ChangeStorage {
    /** 地形、エンティティ、ベッドや仕事場の登録情報。同じ範囲をまとめて差し替える */
    public static final List<String> KINDS = List.of("region", "entities", "poi");

    private static final long MAX_FILE_BYTES = 100L * 1024 * 1024;
    private static final int MAX_IMAGE_BYTES = 10 * 1024 * 1024;
    private static final int MAX_IMAGES = 5;
    private static final Pattern IMAGE_NAME = Pattern.compile("\\d+\\.(png|jpg|webp)");

    private final Path root;

    public ChangeStorage(@Value("${minecraft.changes.path}") String path) {
        this.root = Path.of(path).toAbsolutePath().normalize();
    }

    /** 手元用に書き出したワールド。変更の検出でも、元の状態として使う */
    Path snapshot(long id) {
        return dir(id).resolve("snapshot.zip");
    }

    /** アップロードされた地形ファイル */
    Path upload(long id) {
        return dir(id).resolve("upload");
    }

    /** 取り込む直前の状態。取り消しに使う */
    Path before(long id) {
        return dir(id).resolve("before");
    }

    /** 差し替え中に落ちた場合に備えた、元のファイルの控え */
    Path rollback() {
        return root.resolve("rollback");
    }

    /** 変更前後を見比べる画像 */
    Path preview(long id, String name) {
        return dir(id).resolve("preview").resolve(name + ".png");
    }

    /** 地図の画像。消しても、次に見たときに作り直される */
    Path mapTile(Dimension dimension, Position region) {
        return root.resolve("map").resolve(dimension.name()).resolve("r." + region.x() + "." + region.z() + ".png");
    }

    Path dir(long id) {
        return root.resolve(Long.toString(id));
    }

    static Path regionFile(Path dir, String kind, Position region) {
        return dir.resolve(kind).resolve("r." + region.x() + "." + region.z() + ".mca");
    }

    void saveRegion(long id, String kind, Position region, InputStream in) throws IOException {
        Path target = regionFile(upload(id), kind, region);
        Files.createDirectories(target.getParent());
        Path partial = Files.createTempFile(dir(id), "upload", ".part");

        try {
            copyLimited(in, partial);
            requireReadable(partial);
            Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(partial);
        }
    }

    /** 壊れたファイルは、受け取った時点で断る */
    private static void requireReadable(Path file) {
        try {
            RegionFile.read(file);
        } catch (IOException e) {
            throw new WorldTaskException(WorldErrorCode.BROKEN_UPLOAD, "地形ファイルを読み込めません: " + e.getMessage());
        }
    }

    private static void copyLimited(InputStream in, Path target) throws IOException {
        try (OutputStream out = Files.newOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            long total = 0;
            int read;
            while ((read = in.read(buffer)) != -1) {
                total += read;
                if (total > MAX_FILE_BYTES) {
                    throw new WorldTaskException(WorldErrorCode.INVALID_FILE, "ファイルが大きすぎます");
                }
                out.write(buffer, 0, read);
            }
        }
    }

    void clearUpload(long id) throws IOException {
        FileSystemUtils.deleteRecursively(upload(id));
    }

    List<String> images(long id) {
        try (Stream<Path> files = Files.list(dir(id).resolve("images"))) {
            return files.map(file -> file.getFileName().toString()).sorted().toList();
        } catch (IOException e) {
            return List.of(); // 画像が無ければフォルダも無い
        }
    }

    synchronized void addImage(long id, byte[] bytes) throws IOException {
        String extension = imageExtension(bytes);
        int count = images(id).size();
        if (extension == null || bytes.length > MAX_IMAGE_BYTES || count >= MAX_IMAGES) {
            throw new WorldTaskException(WorldErrorCode.INVALID_FILE, "画像は PNG / JPEG / WebP、10MB 以下、5 枚までです");
        }
        Path dir = Files.createDirectories(dir(id).resolve("images"));
        Files.write(dir.resolve(System.currentTimeMillis() + "" + count + "." + extension), bytes);
    }

    void clearImages(long id) throws IOException {
        FileSystemUtils.deleteRecursively(dir(id).resolve("images"));
    }

    Path image(long id, String name) throws IOException {
        Path file = dir(id).resolve("images").resolve(IMAGE_NAME.matcher(name).matches() ? name : "invalid");
        if (!Files.isRegularFile(file)) throw new NoSuchFileException(name);
        return file;
    }

    // ブラウザで開くものなので、名前ではなく中身で画像と確かめる
    private static String imageExtension(byte[] b) {
        if (b.length < 12) return null;
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "png";
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "jpg";
        if (b[0] == 'R' && b[1] == 'I' && b[2] == 'F' && b[3] == 'F'
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "webp";
        return null;
    }
}
