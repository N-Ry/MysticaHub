package com.github.n_ry.backend.minecraft_server.service;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

/**
 * level.dat に記録された、データパックの有効・無効。datapacks フォルダのものは「file/名前」になる。
 * どちらにも無いものは、次に読み込むときにサーバーが有効にする。
 */
record DatapackSettings(List<String> enabled, List<String> disabled) {
    private static final int COMPOUND = 10;
    private static final int LIST = 9;
    private static final int STRING = 8;
    private static final int MAX_BYTES = 64 * 1024 * 1024;

    static String idOf(String fileName) {
        return "file/" + fileName;
    }

    boolean isEnabled(String fileName) {
        return !disabled.contains(idOf(fileName));
    }

    DatapackSettings with(String fileName, boolean enable) {
        Predicate<String> others = id -> !id.equals(idOf(fileName));
        List<String> on = new ArrayList<>(enabled.stream().filter(others).toList());
        List<String> off = new ArrayList<>(disabled.stream().filter(others).toList());
        (enable ? on : off).add(idOf(fileName));
        return new DatapackSettings(on, off);
    }

    /** datapacks フォルダのものは files の設定に従い、Minecraft に最初から入っているものは今の設定のままにする */
    DatapackSettings withFilesOf(DatapackSettings files) {
        return new DatapackSettings(merge(enabled, files.enabled), merge(disabled, files.disabled));
    }

    private static List<String> merge(List<String> own, List<String> files) {
        Predicate<String> isFile = id -> id.startsWith("file/");
        return Stream.concat(own.stream().filter(isFile.negate()), files.stream().filter(isFile)).toList();
    }

    // ===== level.dat の読み書き =====

    static DatapackSettings read(Path world) throws IOException {
        ByteBuffer nbt = load(world);
        List<String> enabled = List.of();
        List<String> disabled = List.of();

        if (locate(nbt).found()) {
            int type;
            while ((type = nbt.get()) != 0) {
                String name = string(nbt);
                if (type == LIST && name.equals("Enabled")) enabled = strings(nbt);
                else if (type == LIST && name.equals("Disabled")) disabled = strings(nbt);
                else skip(nbt, type);
            }
        }
        return new DatapackSettings(enabled, disabled);
    }

    /** データパックの部分だけを差し替え、ほかの内容は 1 バイトも変えない */
    void write(Path world) throws IOException {
        ByteBuffer nbt = load(world);
        Location location = locate(nbt);
        if (location.found()) skip(nbt, COMPOUND);
        int end = location.found() ? nbt.position() : location.start();

        Path part = Files.createTempFile(world, "level", ".tmp");
        try {
            try (DataOutputStream out = new DataOutputStream(new GZIPOutputStream(Files.newOutputStream(part)))) {
                out.write(nbt.array(), 0, location.start());
                out.writeByte(COMPOUND);
                out.writeUTF("DataPacks");
                writeList(out, "Enabled", enabled);
                writeList(out, "Disabled", disabled);
                out.writeByte(0);
                out.write(nbt.array(), end, nbt.capacity() - end);
            }
            Files.move(part, world.resolve("level.dat"),
                    StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(part);
        }
    }

    private static void writeList(DataOutputStream out, String name, List<String> values) throws IOException {
        out.writeByte(LIST);
        out.writeUTF(name);
        out.writeByte(STRING);
        out.writeInt(values.size());
        for (String value : values) out.writeUTF(value);
    }

    private static ByteBuffer load(Path world) throws IOException {
        byte[] file = Files.readAllBytes(world.resolve("level.dat"));
        try (GZIPInputStream in = new GZIPInputStream(new ByteArrayInputStream(file))) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            out.write(in.readNBytes(MAX_BYTES));
            if (in.read() != -1) throw new IOException("level.dat が大きすぎます");
            return ByteBuffer.wrap(out.toByteArray());
        }
    }

    /** @param start DataPacks の始まり。無い場合は、書き加える位置 */
    private record Location(int start, boolean found) {}

    /** Data の中の DataPacks を探す。見つかれば、nbt はその中身の先頭に進む */
    private static Location locate(ByteBuffer nbt) throws IOException {
        try {
            if (nbt.get() != COMPOUND) throw new IOException("level.dat の形式が不正です");
            string(nbt);
            if (find(nbt, "Data") < 0) throw new IOException("level.dat に Data がありません");

            int dataStart = nbt.position();
            int start = find(nbt, "DataPacks");
            return new Location(start < 0 ? dataStart : start, start >= 0);
        } catch (BufferUnderflowException | IllegalArgumentException e) {
            throw new IOException("level.dat が壊れています", e);
        }
    }

    private static int find(ByteBuffer nbt, String name) throws IOException {
        while (true) {
            int start = nbt.position();
            int type = nbt.get();
            if (type == 0) return -1;
            if (string(nbt).equals(name) && type == COMPOUND) return start;
            skip(nbt, type);
        }
    }

    private static List<String> strings(ByteBuffer nbt) throws IOException {
        int type = nbt.get();
        int size = nbt.getInt();
        List<String> values = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            if (type == STRING) values.add(string(nbt));
            else skip(nbt, type);
        }
        return values;
    }

    private static String string(ByteBuffer nbt) throws IOException {
        int start = nbt.position();
        skip(nbt, STRING);
        return new DataInputStream(new ByteArrayInputStream(nbt.array(), start, nbt.position() - start)).readUTF();
    }

    private static void skip(ByteBuffer nbt, int type) throws IOException {
        switch (type) {
            case 1 -> move(nbt, 1);
            case 2 -> move(nbt, 2);
            case 3, 5 -> move(nbt, 4);
            case 4, 6 -> move(nbt, 8);
            case 7 -> move(nbt, nbt.getInt());
            case STRING -> move(nbt, nbt.getShort() & 0xFFFF);
            case LIST -> {
                int element = nbt.get();
                int size = nbt.getInt();
                for (int i = 0; i < size; i++) skip(nbt, element);
            }
            case COMPOUND -> {
                int child;
                while ((child = nbt.get()) != 0) {
                    string(nbt);
                    skip(nbt, child);
                }
            }
            case 11 -> move(nbt, 4L * nbt.getInt());
            case 12 -> move(nbt, 8L * nbt.getInt());
            default -> throw new IOException("level.dat の型が不正です: " + type);
        }
    }

    private static void move(ByteBuffer nbt, long length) throws IOException {
        if (length < 0 || length > nbt.remaining()) throw new IOException("level.dat の長さが不正です");
        nbt.position(nbt.position() + (int) length);
    }
}
