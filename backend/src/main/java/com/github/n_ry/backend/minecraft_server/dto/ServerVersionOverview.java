package com.github.n_ry.backend.minecraft_server.dto;

import java.time.Instant;
import java.util.List;

/**
 * Minecraft の本体（Leaf）のバージョン
 *
 * @param current      起動に使う jar。選ばれていなければ null
 * @param world        ワールドを最後に保存した Minecraft の版。ワールドが無ければ null
 * @param javaVersion  このサーバーの Java のバージョン
 * @param available    切り替えられる Leaf（今より新しいもの）。配布元に接続できなければ null
 * @param jars         置いてある jar
 * @param lastSwitch   前のバージョンに戻せる切り替え。無ければ null
 * @param stopped      サーバーが止まっていて、切り替えられる状態か
 * @param lastResult   最後に終わったワールドの処理（切り替えの結果を知らせるため）
 */
public record ServerVersionOverview(
        Jar current,
        World world,
        int javaVersion,
        List<Release> available,
        List<Jar> jars,
        LastSwitch lastSwitch,
        boolean stopped,
        WorldOperationResult lastResult,
        boolean canManage
) {
    /** @param minecraftVersion jar から読み取れなければ null */
    public record Jar(String file, String minecraftVersion, Integer worldVersion, long size, boolean current) {}

    public record World(String name, int dataVersion) {}

    /** @param sameVersion 今と同じ Minecraft のバージョンで、ビルドだけが新しい */
    public record Release(String minecraftVersion, int build, String fileName, long size, Instant publishedAt,
                          boolean sameVersion) {}

    /** @param backup 切り替える直前のワールドのバックアップ。ワールドが無かった場合は null */
    public record LastSwitch(String fromFile, String fromVersion, String toVersion, String backup, Instant at) {}

    /** @param plugins 入っているプラグインの対応状況。Modrinth に接続できなければ null */
    public record Plan(Release target, List<PluginCatalog.Compatibility> plugins) {}

    /** @param pluginVersionIds 一緒に入れ替えるプラグインの、Modrinth のバージョン */
    public record SwitchRequest(String version, List<String> pluginVersionIds) {}
}
