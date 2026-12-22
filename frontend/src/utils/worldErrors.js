import {t} from "../i18n/index.js";
import {getFriendlyErrorMessage} from "./errorHandler.js";

const ERROR_KEYS = {
    BUSY: "worldErrors.busy",
    NO_SPACE: "worldErrors.noSpace",
    STOP_TIMEOUT: "worldErrors.stopTimeout",
    BROKEN_BACKUP: "worldErrors.brokenBackup",
    WORLD_NOT_FOUND: "worldErrors.worldNotFound",
    FAILED: "worldErrors.failed",
    INVALID_RANGE: "worldErrors.invalidRange",
    OVERLAP: "worldErrors.overlap",
    INVALID_STATE: "worldErrors.invalidState",
    NO_SNAPSHOT: "worldErrors.noSnapshot",
    INVALID_FILE: "worldErrors.invalidFile",
    BROKEN_UPLOAD: "worldErrors.brokenUpload",
    NEWER_VERSION: "worldErrors.newerVersion",
    MISSING_CHUNKS: "worldErrors.missingChunks",
    CONFLICT: "worldErrors.conflict",
    ALREADY_PROPOSED: "worldErrors.alreadyProposed",
    TOO_LARGE: "worldErrors.tooLarge",
    BROKEN_WORLD: "worldErrors.brokenWorld",
    UNREADABLE_FILE: "worldErrors.unreadableFile",
    VERSION_MISMATCH: "worldErrors.versionMismatch",
    INVALID_DATAPACK: "worldErrors.invalidDatapack",
    DATAPACK_NOT_SWITCHED: "worldErrors.datapackNotSwitched",
    INVALID_PLUGIN: "worldErrors.invalidPlugin",
    PLUGINS_UNSUPPORTED: "worldErrors.pluginsUnsupported",
    PLUGIN_IN_USE: "worldErrors.pluginInUse",
    CATALOG_UNAVAILABLE: "worldErrors.catalogUnavailable",
    NO_COMPATIBLE_VERSION: "worldErrors.noCompatibleVersion",
    DOWNLOAD_MISMATCH: "worldErrors.downloadMismatch",
    SERVER_NOT_STOPPED: "worldErrors.serverNotStopped",
    VERSION_SOURCE_UNAVAILABLE: "worldErrors.versionSourceUnavailable",
    INVALID_SERVER_JAR: "worldErrors.invalidServerJar",
    DOWNGRADE_NOT_ALLOWED: "worldErrors.downgradeNotAllowed",
    JAVA_UNSUPPORTED: "worldErrors.javaUnsupported",
};

/** 裏で進んだ処理の結果（WorldErrorCode）を表示用の文言にする */
export const getWorldResultMessage = (code) => t(ERROR_KEYS[code] ?? ERROR_KEYS.FAILED);

/** ワールドを扱う API のエラーを表示用の文言にする */
export const getWorldErrorMessage = (error) =>
    ERROR_KEYS[error.code] ? t(ERROR_KEYS[error.code]) : getFriendlyErrorMessage(error);
