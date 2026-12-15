package com.github.n_ry.backend.minecraft_server.service;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Enumeration;
import java.util.function.UnaryOperator;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;

/** ワールドの ZIP の読み取り。壊れている、または不正な内容の場合は ZipException になる */
public final class WorldArchive {
    private WorldArchive() {}

    public static ZipFile open(Path file) throws IOException {
        try {
            return new ZipFile(file.toFile(), StandardCharsets.UTF_8);
        } catch (ZipException e) {
            // Windows で圧縮すると、日本語のファイル名が MS932 になることがある
            return new ZipFile(file.toFile(), Charset.forName("MS932"));
        }
    }

    /** @param toPath ZIP 内の名前から展開先の相対パスを決める。null を返したものは展開しない */
    public static void extract(ZipFile zip, Path target, UnaryOperator<String> toPath) throws IOException {
        Files.createDirectories(target);
        WorldTaskRunner.requireSpace(target, zip.stream()
                .filter(entry -> toPath.apply(entry.getName()) != null)
                .mapToLong(entry -> Math.max(entry.getSize(), 0))
                .sum());

        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            ZipEntry entry = entries.nextElement();
            String name = toPath.apply(entry.getName());
            if (name == null || entry.isDirectory()) continue;

            Path path = target.resolve(name).normalize();
            if (!path.startsWith(target)) throw new ZipException("不正なパスを含んでいます");

            Files.createDirectories(path.getParent());
            try (OutputStream out = Files.newOutputStream(path)) {
                copyVerified(zip, entry, out);
            }
        }
    }

    /** 最後まで読み、すべての内容が壊れていないことを確かめる */
    public static void verify(ZipFile zip) throws IOException {
        Enumeration<? extends ZipEntry> entries = zip.entries();
        while (entries.hasMoreElements()) {
            copyVerified(zip, entries.nextElement(), OutputStream.nullOutputStream());
        }
    }

    /** ZipFile は CRC もサイズも検証しないため、自分で確かめる */
    private static void copyVerified(ZipFile zip, ZipEntry entry, OutputStream out) throws IOException {
        CRC32 crc = new CRC32();
        long remaining = entry.getSize();
        byte[] buffer = new byte[64 * 1024];

        try (InputStream in = zip.getInputStream(entry)) {
            int read;
            while ((read = in.read(buffer)) != -1) {
                remaining -= read;
                // 申告より大きく膨らむファイルで、ディスクを埋められないようにする
                if (remaining < 0) throw broken(entry);
                crc.update(buffer, 0, read);
                out.write(buffer, 0, read);
            }
        } catch (EOFException e) {
            throw broken(entry);
        }
        if (remaining != 0 || crc.getValue() != entry.getCrc()) throw broken(entry);
    }

    private static ZipException broken(ZipEntry entry) {
        return new ZipException("内容が壊れています: " + entry.getName());
    }
}
