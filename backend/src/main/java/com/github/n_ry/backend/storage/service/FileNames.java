package com.github.n_ry.backend.storage.service;

import java.util.Locale;
import java.util.regex.Pattern;

/** 新しい版の候補を探すための、ファイル名の比べ方 */
final class FileNames {
    // 末尾の「 (1)」「_v2」「-1.2」「 ver.3」など、版や複製を表す部分
    private static final Pattern COPY_SUFFIX = Pattern.compile("\\s*\\(\\d+\\)$");
    private static final Pattern VERSION_SUFFIX =
            Pattern.compile("[\\s_.-]*(v|ver\\.?|version)?\\s*\\d+([._]\\d+)*$", Pattern.CASE_INSENSITIVE);

    private FileNames() {}

    /** 拡張子（小文字、ドットなし）。無ければ空文字 */
    static String extension(String name) {
        int dot = name.lastIndexOf('.');
        return dot <= 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    /** 拡張子と、末尾の版や複製を表す部分を除いた、小文字の名前。それで空になるなら、拡張子だけを除く */
    static String baseName(String name) {
        String stripped = name.strip();
        int dot = stripped.lastIndexOf('.');
        String withoutExtension = (dot <= 0 ? stripped : stripped.substring(0, dot)).toLowerCase(Locale.ROOT);
        String base = VERSION_SUFFIX.matcher(COPY_SUFFIX.matcher(withoutExtension).replaceAll("")).replaceAll("").strip();
        return base.isEmpty() ? withoutExtension : base;
    }

    /** 同じファイルの別の版らしいか */
    static boolean looksLikeSameFile(String a, String b) {
        return extension(a).equals(extension(b)) && baseName(a).equals(baseName(b));
    }
}
