package com.github.n_ry.backend.auth.controller;

import com.github.n_ry.backend.auth.dto.DisplayNameRequest;
import com.github.n_ry.backend.auth.dto.LoginRequest;
import com.github.n_ry.backend.auth.dto.RegisterRequest;
import com.github.n_ry.backend.auth.dto.UserResponse;
import com.github.n_ry.backend.auth.dto.UsernameRequest;
import com.github.n_ry.backend.auth.model.SecurityUser;
import com.github.n_ry.backend.auth.service.AccountException;
import com.github.n_ry.backend.auth.service.AuthService;
import com.github.n_ry.backend.user.model.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/auth")
public class AuthController {
    private final AuthService authService;
    private final SecurityContextRepository securityContextRepository;

    public AuthController(AuthService authService, SecurityContextRepository securityContextRepository) {
        this.authService = authService;
        this.securityContextRepository = securityContextRepository;
    }

    @PostMapping("/register")
    public ResponseEntity<UserResponse> register(@RequestBody RegisterRequest request) {
        User user = authService.register(
                        request.email(),
                        request.password(),
                        request.displayName(),
                        request.username()
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(UserResponse.from(user));
    }

    @ExceptionHandler(AccountException.class)
    public ResponseEntity<?> handleAccountError(AccountException e) {
        return ResponseEntity.status(e.getCode().status()).body(
                Map.of("success", false, "error", e.getCode().name())
        );
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        try {
            Authentication authentication = authService.authenticate(
                    request.email(),
                    request.password()
            );

            SecurityContext context = SecurityContextHolder.createEmptyContext();

            context.setAuthentication(authentication);

            SecurityContextHolder.setContext(context);

            securityContextRepository.saveContext(context, httpRequest, httpResponse);

            User user = authService.recordLogin(authentication);

            return ResponseEntity.ok(UserResponse.from(user));

        } catch (LockedException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                    Map.of(
                            "success", false,
                            "error", "ACCOUNT_LOCKED",
                            "message", "アカウントがロックされています"
                    )
            );
        } catch (DisabledException e) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(
                    Map.of(
                            "success", false,
                            "error", "ACCOUNT_DISABLED",
                            "message", "アカウントが有効化されていません"
                    )
            );
        } catch (BadCredentialsException e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(
                    Map.of(
                            "success", false,
                            "error", "BAD_CREDENTIALS",
                            "message", "メールアドレスまたはパスワードが正しくありません"
                    )
            );
        }
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(Authentication authentication) {
        User user = authService.findUser(authentication);

        return ResponseEntity.ok(UserResponse.from(user));
    }

    @PostMapping("/me/username")
    public UserResponse createUsername(@RequestBody UsernameRequest request, Authentication authentication) {
        User user = authService.createUsername(authentication, request.username());

        // セッションが持つユーザー情報にも反映する
        ((SecurityUser) authentication.getPrincipal()).getUser().setUsername(user.getUsername());
        return UserResponse.from(user);
    }

    @PutMapping("/me/display-name")
    public UserResponse updateDisplayName(@RequestBody DisplayNameRequest request, Authentication authentication) {
        User user = authService.updateDisplayName(authentication, request.displayName());

        // セッションが持つユーザー情報にも反映する
        ((SecurityUser) authentication.getPrincipal()).getUser().setDisplayName(user.getDisplayName());
        return UserResponse.from(user);
    }

    @GetMapping("/csrf")
    public ResponseEntity<Void> csrf(CsrfToken token) {
        return ResponseEntity.ok().build();
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(HttpServletRequest request) {
        SecurityContextHolder.clearContext();

        var session = request.getSession(false);

        if (session != null) {
            session.invalidate();
        }

        return ResponseEntity.noContent().build();
    }
}
