package com.github.n_ry.backend.world_change.region;

import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.zip.GZIPInputStream;
import java.util.zip.InflaterInputStream;

/**
 * .mca ファイル（32×32 チャンク）。チャンクは圧縮されたまま持ち、差し替えても中身を作り直さない。
 */
public final class RegionFile {
    public static final int SIZE = 32;
    private static final int SECTOR = 4096;
    private static final int MAX_CHUNK_BYTES = 64 * 1024 * 1024;

    /** data は先頭 1 バイトが圧縮形式、残りが本体 */
    public record Chunk(byte[] data, int timestamp) {
        public Map<String, Object> decode() throws IOException {
            InputStream body = new ByteArrayInputStream(data, 1, data.length - 1);

            try (InputStream in = switch (data[0]) {
                case 1 -> new GZIPInputStream(body);
                case 2 -> new InflaterInputStream(body);
                case 3 -> body;
                // 0x80 以上は 1MB を超えて別ファイルに分かれたチャンク、4 は LZ4
                default -> throw new IOException("対応していない圧縮形式です: " + (data[0] & 0xFF));
            }) {
                byte[] bytes = in.readNBytes(MAX_CHUNK_BYTES + 1);
                if (bytes.length > MAX_CHUNK_BYTES) throw new IOException("チャンクが大きすぎます");
                return Nbt.read(bytes);
            }
        }

        /** 本体が別ファイル（.mcc）にあり、このデータだけでは復元できない */
        public boolean isExternal() {
            return (data[0] & 0x80) != 0;
        }
    }

    private final Chunk[] chunks = new Chunk[SIZE * SIZE];

    /** 座標はワールド全体でのチャンク座標 */
    public Chunk get(int chunkX, int chunkZ) {
        return chunks[index(chunkX, chunkZ)];
    }

    /** chunk が null なら取り除く */
    public void set(int chunkX, int chunkZ, Chunk chunk) throws IOException {
        if (chunk != null && chunk.isExternal()) {
            throw new IOException("1MB を超えるチャンクは差し替えに対応していません");
        }
        chunks[index(chunkX, chunkZ)] = chunk;
    }

    private static int index(int chunkX, int chunkZ) {
        return Math.floorMod(chunkX, SIZE) + Math.floorMod(chunkZ, SIZE) * SIZE;
    }

    /** ファイルが無い場合と、Minecraft が作る 0 バイトのファイルは、空として扱う */
    public static RegionFile read(Path file) throws IOException {
        return Files.exists(file) ? parse(Files.readAllBytes(file)) : new RegionFile();
    }

    public static RegionFile parse(byte[] bytes) throws IOException {
        RegionFile region = new RegionFile();
        if (bytes.length == 0) return region;
        if (bytes.length < SECTOR * 2) throw new IOException("地形ファイルが途中で終わっています");

        ByteBuffer in = ByteBuffer.wrap(bytes);
        for (int i = 0; i < region.chunks.length; i++) {
            int location = in.getInt(i * 4);
            if (location == 0) continue;

            long offset = (long) (location >>> 8) * SECTOR;
            if (offset < SECTOR * 2 || offset + 5 > bytes.length) throw new IOException("チャンクの位置が不正です");

            int length = in.getInt((int) offset);
            if (length < 1 || offset + 4 + length > bytes.length) throw new IOException("チャンクの長さが不正です");

            byte[] data = new byte[length];
            in.get((int) offset + 4, data);
            region.chunks[i] = new Chunk(data, in.getInt(SECTOR + i * 4));
        }
        return region;
    }

    public void write(Path file) throws IOException {
        ByteBuffer header = ByteBuffer.allocate(SECTOR * 2);
        int sector = 2;

        for (int i = 0; i < chunks.length; i++) {
            if (chunks[i] == null) continue;
            int count = sectors(chunks[i]);
            if (count > 255) throw new IOException("チャンクが大きすぎます");

            header.putInt(i * 4, sector << 8 | count);
            header.putInt(SECTOR + i * 4, chunks[i].timestamp());
            sector += count;
        }

        try (OutputStream out = new BufferedOutputStream(Files.newOutputStream(file))) {
            out.write(header.array());
            for (Chunk chunk : chunks) {
                if (chunk == null) continue;
                out.write(ByteBuffer.allocate(4).putInt(chunk.data().length).array());
                out.write(chunk.data());
                out.write(new byte[sectors(chunk) * SECTOR - 4 - chunk.data().length]);
            }
        }
    }

    private static int sectors(Chunk chunk) {
        return Math.ceilDiv(4 + chunk.data().length, SECTOR);
    }
}
