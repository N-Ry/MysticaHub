package com.github.n_ry.backend.user.model;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** ユーザーネーム（アドレスの @ より前）の決まり。形式はフロントエンドの utils/username.js と揃える */
public final class Username {
    public static final String DOMAIN = "@mystica.jp";

    /** 英小文字と数字で始まり、終わる 3〜30 文字。間には . _ - も使えるが、続けては使えない */
    private static final Pattern FORMAT = Pattern.compile("[a-z0-9](?:[a-z0-9]|[._-](?=[a-z0-9])){2,29}");

    /** 運営やシステムのアドレスと誤解されるもの */
    private static final Set<String> RESERVED = Set.of(
            "abuse", "admin", "administrator", "contact", "hostmaster", "info", "mail", "mailer-daemon",
            "moderator", "mystica", "mysticahub", "no-reply", "noreply", "official", "postmaster",
            "root", "security", "staff", "support", "system", "webmaster"
    );

    private Username() {}

    /** 大文字と小文字の違いだけの別名を作れないよう、小文字に揃える */
    public static String normalize(String value) {
        return value == null ? "" : value.strip().toLowerCase(Locale.ROOT);
    }

    public static boolean isValid(String username) {
        return FORMAT.matcher(username).matches();
    }

    public static boolean isReserved(String username) {
        return RESERVED.contains(username);
    }
}
