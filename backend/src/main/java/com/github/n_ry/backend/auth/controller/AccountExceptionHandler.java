package com.github.n_ry.backend.auth.controller;

import com.github.n_ry.backend.auth.service.AccountException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

@RestControllerAdvice
public class AccountExceptionHandler {
    @ExceptionHandler(AccountException.class)
    public ResponseEntity<?> handleAccountError(AccountException e) {
        return ResponseEntity.status(e.getCode().status()).body(
                Map.of("success", false, "error", e.getCode().name())
        );
    }
}
