package com.github.n_ry.backend.minecraft_server.service;

import com.github.n_ry.backend.minecraft_server.dto.WorldErrorCode;
import lombok.Getter;

@Getter
public class WorldTaskException extends RuntimeException {
    private final WorldErrorCode code;

    public WorldTaskException(WorldErrorCode code, String message) {
        super(message);
        this.code = code;
    }
}
