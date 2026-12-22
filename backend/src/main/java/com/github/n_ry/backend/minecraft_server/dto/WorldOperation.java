package com.github.n_ry.backend.minecraft_server.dto;

/** 同時に 1 つだけ実行される、ワールド全体に関わる処理 */
public enum WorldOperation { NONE, BACKUP, RESTORE, SNAPSHOT, CHECK, MERGE, REVERT, OVERRIDE_CHECK, OVERRIDE, EXPORT, VERSION_CHANGE, VERSION_ROLLBACK }
