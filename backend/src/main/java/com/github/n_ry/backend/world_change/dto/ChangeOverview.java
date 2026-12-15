package com.github.n_ry.backend.world_change.dto;

import com.github.n_ry.backend.minecraft_server.dto.WorldOperationResult;

import java.util.List;

public record ChangeOverview(List<WorldChangeResponse> changes, WorldOperationResult lastResult) {}
