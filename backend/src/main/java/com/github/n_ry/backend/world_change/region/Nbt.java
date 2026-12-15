package com.github.n_ry.backend.world_change.region;

import java.io.IOException;
import java.nio.BufferUnderflowException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Minecraft の NBT 形式の読み取り。compound は Map、list は List になる。
 * 配列は内容で比較できるよう ByteBuffer / IntBuffer / LongBuffer で返す。
 */
public final class Nbt {
    private static final int MAX_DEPTH = 512;

    private final ByteBuffer in;

    private Nbt(byte[] bytes) {
        this.in = ByteBuffer.wrap(bytes);
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> read(byte[] bytes) throws IOException {
        try {
            Nbt nbt = new Nbt(bytes);
            if (nbt.in.get() != 10) throw new IOException("NBT の先頭が compound ではありません");
            nbt.string();
            return (Map<String, Object>) nbt.value(10, 0);
        } catch (BufferUnderflowException e) {
            throw new IOException("NBT が途中で終わっています", e);
        }
    }

    private Object value(int type, int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException("NBT の入れ子が深すぎます");

        return switch (type) {
            case 1 -> in.get();
            case 2 -> in.getShort();
            case 3 -> in.getInt();
            case 4 -> in.getLong();
            case 5 -> in.getFloat();
            case 6 -> in.getDouble();
            case 7 -> array(1);
            case 8 -> string();
            case 9 -> list(depth);
            case 10 -> compound(depth);
            case 11 -> array(Integer.BYTES).asIntBuffer();
            case 12 -> array(Long.BYTES).asLongBuffer();
            default -> throw new IOException("NBT の型が不正です: " + type);
        };
    }

    private Map<String, Object> compound(int depth) throws IOException {
        Map<String, Object> map = new HashMap<>();
        int type;
        while ((type = in.get()) != 0) {
            String name = string();
            map.put(name, value(type, depth + 1));
        }
        return map;
    }

    private List<Object> list(int depth) throws IOException {
        int type = in.get();
        int size = in.getInt();

        // 壊れた件数で大量のメモリを確保しないよう、残りのバイト数と照らし合わせる
        if (size > 0 && (type == 0 || size > in.remaining())) throw new IOException("NBT の件数が不正です");

        List<Object> list = new ArrayList<>(Math.max(size, 0));
        for (int i = 0; i < size; i++) {
            list.add(value(type, depth + 1));
        }
        return list;
    }

    private ByteBuffer array(int elementSize) throws IOException {
        return slice((long) in.getInt() * elementSize);
    }

    private String string() throws IOException {
        // 本来は Modified UTF-8。比較に使うだけなので、特殊な文字の違いは問題にならない
        return StandardCharsets.UTF_8.decode(slice(in.getShort() & 0xFFFF)).toString();
    }

    private ByteBuffer slice(long length) throws IOException {
        if (length < 0 || length > in.remaining()) throw new IOException("NBT の長さが不正です");

        ByteBuffer slice = in.slice(in.position(), (int) length);
        in.position(in.position() + (int) length);
        return slice;
    }
}
