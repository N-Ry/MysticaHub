package com.github.n_ry.backend.auth.handler;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.Map;

@Component
public class LoginFailureHandler implements AuthenticationFailureHandler {

    private final ObjectMapper objectMapper;

    public LoginFailureHandler(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    @Override
    public void onAuthenticationFailure(
            HttpServletRequest request,
            HttpServletResponse response,
            AuthenticationException exception
    ) throws IOException {

        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");

        if (exception instanceof DisabledException) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);

            objectMapper.writeValue(response.getWriter(), Map.of(
                    "success", false,
                    "error", "ACCOUNT_DISABLED",
                    "message", "このアカウントは有効化されていません"
            ));
            return;
        }

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);

        objectMapper.writeValue(response.getWriter(), Map.of(
                "success", false,
                "error", "AUTHENTICATION_FAILED",
                "message", "ユーザー名またはパスワードが正しくありません"
        ));
    }
}
