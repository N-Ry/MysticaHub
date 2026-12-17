package com.github.n_ry.backend.minecraft_server.dto;

import java.util.List;

/**
 * @param supported       Paper 系のサーバーで動いているか。違う場合、プラグインは読み込まれない
 * @param running         サーバーが動いていて、変更が再起動まで反映されない状態か
 * @param pendingRemovals 起動した後に削除され、再起動まで動き続けるもののファイル名
 */
public record PluginOverview(
        boolean supported,
        boolean running,
        List<Plugin> plugins,
        List<String> pendingRemovals,
        boolean canDownload,
        boolean canManage
) {
    /**
     * @param name           plugin.yml の名前。jar から読み取れなかった場合は null（ほかの項目も空）
     * @param missingDepends 必須なのに入っていないプラグインの名前
     * @param pending        起動した後に追加・置き換えされ、再起動まで読み込まれない
     */
    public record Plugin(
            String file,
            String name,
            String version,
            String description,
            List<String> authors,
            List<String> missingDepends,
            boolean pending
    ) {}
}
