package com.github.n_ry.backend.minecraft_server.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.*;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class MinecraftFileService {
    @Value("${minecraft.data.path}")
    private String DATA_PATH;

    private final WorldLocator worldLocator;

    public MinecraftFileService(WorldLocator worldLocator) {
        this.worldLocator = worldLocator;
    }

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter
            .ofPattern("yyyy/MM/dd HH:mm:ss")
            .withZone(ZoneId.systemDefault());

    // セキュリティ対策：ディレクトリトラバーサルを防ぎ、必ずserverPath内かチェック
    private Path resolveAndCheckPath(String requestedPath) {
        Path baseDir = Paths.get(DATA_PATH).toAbsolutePath().normalize();
        Path targetPath = baseDir.resolve(requestedPath == null ? "" : requestedPath).normalize();
        if (!targetPath.startsWith(baseDir)) {
            throw new SecurityException("不正なパスへのアクセスです");
        }
        return targetPath;
    }

    public boolean isInsideWorld(String pathStr) throws IOException {
        // 先頭の "/" は絶対パスとして扱われるため取り除く
        Path path = resolveAndCheckPath(pathStr.replaceFirst("^/+", ""));
        return path.startsWith(worldLocator.worldDir());
    }

    private static final List<Charset> READ_CHARSETS = List.of(
            StandardCharsets.UTF_8,
            Charset.forName("MS932")
    );

    private static final long MAX_EDITOR_FILE_SIZE_BYTES = 1024 * 1024;

    private boolean looksLikeBinary(byte[] bytes) {
        int limit = Math.min(bytes.length, 8192);

        for (int i = 0; i < limit; i++) {
            if (bytes[i] == 0) {
                return true;
            }
        }

        return false;
    }

    private String decodeText(byte[] bytes) throws IOException {
        for (Charset charset : READ_CHARSETS) {
            try {
                return charset.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            } catch (CharacterCodingException ignored) {
                // 次の文字コードを試す
            }
        }

        throw new IOException("対応していない文字コードのファイルです");
    }

    // ファイル・フォルダ一覧の取得
    public List<Map<String, Object>> getFilesList(String pathStr) throws IOException {
        Path dirPath = resolveAndCheckPath(pathStr);
        if (!Files.isDirectory(dirPath)) throw new IllegalArgumentException("ディレクトリではありません");

        try (Stream<Path> paths = Files.list(dirPath)) {
            return paths.map(path -> {
                        try {
                            BasicFileAttributes attr = Files.readAttributes(path, BasicFileAttributes.class);

                            return Map.<String, Object>of(
                                    "name", path.getFileName().toString(),
                                    "isDirectory", Files.isDirectory(path),
                                    "size", attr.size(),
                                    "lastModified", DATE_FORMATTER.format(attr.lastModifiedTime().toInstant())
                            );
                        } catch (IOException e) {
                            return Map.<String, Object>of(
                                    "name", path.getFileName().toString(),
                                    "error", true
                            );
                        }
                    })
                    .sorted((a, b) -> {
                        boolean aIsDir = Boolean.TRUE.equals(a.get("isDirectory"));
                        boolean bIsDir = Boolean.TRUE.equals(b.get("isDirectory"));
                        if (aIsDir == bIsDir) {
                            String aName = String.valueOf(a.get("name"));
                            String bName = String.valueOf(b.get("name"));
                            return aName.compareToIgnoreCase(bName);
                        }
                        return aIsDir ? -1 : 1;
                    })
                    .collect(Collectors.toList());
        }
    }

    // ファイル内容の読み込み（エディター用）
    public String readFile(String pathStr) throws IOException {
        Path filePath = resolveAndCheckPath(pathStr);
        return Files.readString(filePath);
    }

    // ファイルの保存（エディターから）
    public void saveFile(String pathStr, String content) throws IOException {
        Path filePath = resolveAndCheckPath(pathStr);
        Files.writeString(filePath, content, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.CREATE);
    }

    // ダウンロード用のパス取得
    public Path getFilePath(String pathStr) {
        return resolveAndCheckPath(pathStr);
    }

    public void uploadFile(String pathStr, MultipartFile file) throws IOException {
        Path dirPath = resolveAndCheckPath(pathStr);
        if (!Files.exists(dirPath)) {
            Files.createDirectories(dirPath);
        }
        if (!Files.isDirectory(dirPath)) {
            throw new IllegalArgumentException("アップロード先がディレクトリではありません");
        }

        Path targetFilePath = dirPath.resolve(file.getOriginalFilename()).normalize();

        // ディレクトリトラバーサル対策
        Path baseDir = Paths.get(DATA_PATH).toAbsolutePath().normalize();
        if (!targetFilePath.startsWith(baseDir)) {
            throw new SecurityException("不正なパスへのファイル保存です");
        }

        file.transferTo(targetFilePath.toFile());
    }

    public void deleteFile(String pathStr) throws IOException {
        Path targetPath = resolveAndCheckPath(pathStr);

        if (!Files.exists(targetPath)) {
            throw new IllegalArgumentException("対象のファイルまたはフォルダが存在しません");
        }

        // ルートディレクトリそのものを誤って削除しないための保護
        Path baseDir = Paths.get(DATA_PATH).toAbsolutePath().normalize();
        if (targetPath.equals(baseDir)) {
            throw new SecurityException("ルートディレクトリ自体を削除することはできません");
        }

        // 再帰的に削除（フォルダの中身も含めて削除する場合）
        try (Stream<Path> walk = Files.walk(targetPath)) {
            walk.sorted(java.util.Comparator.reverseOrder())
                    .forEach(path -> {
                        try {
                            Files.delete(path);
                        } catch (IOException e) {
                            throw new RuntimeException("削除に失敗しました: " + path.getFileName(), e);
                        }
                    });
        }
    }
}
