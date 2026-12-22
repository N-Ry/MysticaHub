package com.github.n_ry.backend.minecraft_server.dto;

import java.util.List;

/** Modrinth から探して入れるプラグイン。Modrinth の応答はそのまま返さず、画面に要る項目だけを移す */
public interface PluginCatalog {
    /**
     * @param gameVersion 絞り込みに使ったサーバーの Minecraft の版。分からず絞り込んでいなければ null
     * @param total       条件に合う数（ページをまたいだ合計）
     */
    record SearchResult(String gameVersion, int total, int pageSize, List<Project> hits) {}

    /** @param iconUrl Modrinth の配布用ホストのものだけ。それ以外は null */
    record Project(String id, String slug, String title, String description, String author,
                   String iconUrl, long downloads) {}

    /**
     * @param type     release / beta / alpha
     * @param fileName 入れたときの jar の名前
     */
    record Version(String id, String name, String versionNumber, String type, String published,
                   String fileName, long size) {}

    /**
     * 入れる前に確かめる内容
     *
     * @param dependencies 必須の依存（依存の依存も含む）
     */
    record InstallPlan(String gameVersion, Project project, Version version, List<Dependency> dependencies) {}

    /**
     * @param version   一緒に入れるバージョン。このサーバーで使えるものが無ければ null
     * @param installed すでに入っていると見られる（jar が Modrinth のものと一致するか、名前が同じ）
     */
    record Dependency(Project project, Version version, boolean installed) {}

    /**
     * 入っているプラグインのうち、Modrinth から入れたものの更新の有無
     *
     * @param gameVersion 更新を探すときに使ったサーバーの Minecraft の版。分からなければ null
     */
    record UpdateCheck(String gameVersion, List<Update> plugins) {}

    /**
     * @param file           plugins フォルダの jar の名前
     * @param currentVersion 今の jar の、Modrinth でのバージョン番号
     * @param latest         新しいバージョン。今のものが最新なら null
     */
    record Update(String file, Project project, String currentVersion, Version latest) {}

    /**
     * 入っているプラグインが、切り替え先の Minecraft の版で使えるか
     *
     * @param name           plugin.yml の名前。読めなければ null
     * @param project        Modrinth のプロジェクト。Modrinth から入れたものでなければ null
     * @param currentVersion 今の jar の、Modrinth でのバージョン番号
     * @param update         一緒に入れられる新しいバージョン（status が UPDATE のときだけ）
     */
    record Compatibility(String file, String name, Project project, String currentVersion, Version update,
                         Status status) {
        public enum Status {
            /** 新しいバージョンに入れ替えれば使える */
            UPDATE,
            /** 今のバージョンのまま使える */
            COMPATIBLE,
            /** Modrinth に、切り替え先で使えるバージョンが無い */
            NONE,
            /** Modrinth から入れたものではなく、分からない */
            UNKNOWN
        }
    }

    record InstallRequest(List<String> versionIds) {}
}
