package com.github.n_ry.backend.auth.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * ログイン中にロックされたユーザーのセッションを破棄する。
 * セッション内のユーザー情報はログイン時のものなので、リクエストごとに最新の状態を確認する。
 */
public class LockedUserFilter extends OncePerRequestFilter {
    // 古いセッションが残っていても、別のアカウントでログインし直せるようにする
    private static final Set<String> PUBLIC_PATHS =
            Set.of("/api/auth/login", "/api/auth/register", "/api/auth/logout");

    private final UserDetailsService userDetailsService;

    public LockedUserFilter(UserDetailsService userDetailsService) {
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return PUBLIC_PATHS.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain
    ) throws ServletException, IOException {
        if (!isLocked(SecurityContextHolder.getContext().getAuthentication())) {
            chain.doFilter(request, response);
            return;
        }

        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) session.invalidate();

        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"error\":\"ACCOUNT_LOCKED\",\"code\":\"ACCOUNT_LOCKED\"}");
    }

    private boolean isLocked(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserDetails)) return false;

        UserDetails latest = userDetailsService.loadUserByUsername(authentication.getName());
        return latest != null && !latest.isAccountNonLocked();
    }
}
