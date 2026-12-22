package com.github.n_ry.backend.minecraft_server.dto;

/** 画面側で文言に変換する。追加したら i18n の worldErrors にも足す */
public enum WorldErrorCode {
    /** 起動・停止の途中、または別の処理中 */
    BUSY,
    NO_SPACE,
    STOP_TIMEOUT,
    BROKEN_BACKUP,
    WORLD_NOT_FOUND,
    FAILED,

    INVALID_RANGE,
    OVERLAP,
    INVALID_STATE,
    NO_SNAPSHOT,
    INVALID_FILE,
    BROKEN_UPLOAD,
    NEWER_VERSION,
    MISSING_CHUNKS,
    CONFLICT,

    /** 1 人が同時に出せる全上書きの提案は 1 件まで */
    ALREADY_PROPOSED,
    TOO_LARGE,
    BROKEN_WORLD,
    /** 版の違いを確認した後に、サーバーの版が変わった */
    VERSION_MISMATCH,

    INVALID_DATAPACK,
    /** サーバーが有効・無効の切り替えを受け付けなかった */
    DATAPACK_NOT_SWITCHED,

    INVALID_PLUGIN,
    /** Paper 系のサーバーで動いていない */
    PLUGINS_UNSUPPORTED,
    /** 稼働中は、終了時にプラグインがデータを書き戻してしまう */
    PLUGIN_IN_USE,
    /** Modrinth に接続できない、または想定外の応答が返った */
    CATALOG_UNAVAILABLE,
    /** このサーバーの Minecraft の版と Paper で使えるものが無い */
    NO_COMPATIBLE_VERSION,
    /** ダウンロードしたファイルが、Modrinth の示す大きさやハッシュと合わない */
    DOWNLOAD_MISMATCH
}
