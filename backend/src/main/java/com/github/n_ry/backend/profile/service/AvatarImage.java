package com.github.n_ry.backend.profile.service;

import com.github.n_ry.backend.auth.service.AccountException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;

/**
 * 受け取った画像を、アイコン用の正方形の PNG に描き直す。
 * 元のファイルは保存しないため、画像以外のデータや撮影場所などの情報は残らない。
 */
final class AvatarImage {
    /** フロントエンドの utils/avatarImage.js と揃える */
    private static final int SIZE = 256;

    /** 画面側で縮小してから送られるため、これを超えるのは画面を通さない送信だけ */
    private static final int MAX_BYTES = 2 * 1024 * 1024;
    private static final int MAX_SIDE = 1024;
    private static final Set<String> FORMATS = Set.of("png", "jpeg");

    private AvatarImage() {}

    static byte[] normalize(byte[] source) {
        if (source.length > MAX_BYTES) throw invalid();

        try {
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            ImageIO.write(crop(read(source)), "png", output);
            return output.toByteArray();
        } catch (IOException | RuntimeException e) {
            // 壊れた画像では、ImageIO が IOException 以外も投げる
            throw invalid();
        }
    }

    private static BufferedImage read(byte[] source) throws IOException {
        try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(source))) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw invalid();

            ImageReader reader = readers.next();
            try {
                if (!FORMATS.contains(reader.getFormatName().toLowerCase(Locale.ROOT))) throw invalid();

                // 小さなファイルでも展開すると巨大になる画像があるため、展開する前に確認する
                reader.setInput(input);
                if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) throw invalid();

                return reader.read(0);
            } finally {
                reader.dispose();
            }
        }
    }

    private static BufferedImage crop(BufferedImage source) {
        int side = Math.min(source.getWidth(), source.getHeight());
        int x = (source.getWidth() - side) / 2;
        int y = (source.getHeight() - side) / 2;

        BufferedImage result = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = result.createGraphics();
        try {
            graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            graphics.drawImage(source, 0, 0, SIZE, SIZE, x, y, x + side, y + side, null);
        } finally {
            graphics.dispose();
        }
        return result;
    }

    private static AccountException invalid() {
        return new AccountException(AccountException.Code.INVALID_AVATAR);
    }
}
