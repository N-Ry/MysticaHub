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
    OLDER_VERSION
}
