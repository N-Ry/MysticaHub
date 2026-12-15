package com.github.n_ry.backend.minecraft_server.dto;

import java.time.Instant;

/** error は成功時 null */
public record WorldOperationResult(WorldOperation operation, WorldErrorCode error, Instant finishedAt) {}
