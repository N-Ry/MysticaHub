package com.github.n_ry.backend.minecraft_server.controller;

import com.github.n_ry.backend.minecraft_server.service.WorldTaskException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.nio.file.NoSuchFileException;
import java.util.Map;

@RestControllerAdvice
public class WorldTaskExceptionHandler {
    @ExceptionHandler(WorldTaskException.class)
    public ResponseEntity<Map<String, String>> handleTaskError(WorldTaskException e) {
        return ResponseEntity.status(HttpStatus.CONFLICT)
                .body(Map.of("error", e.getMessage(), "code", e.getCode().name()));
    }

    @ExceptionHandler(NoSuchFileException.class)
    public ResponseEntity<Map<String, String>> handleNotFound() {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "対象が見つかりません"));
    }
}
