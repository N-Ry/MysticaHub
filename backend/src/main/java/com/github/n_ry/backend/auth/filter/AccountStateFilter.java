package com.github.n_ry.backend.auth.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * ログイン中に行われたロックとロールの変更を、すぐに反映する。
 * ロックされたユーザーはセッションを破棄し、ロールが変わったユーザーはセッション内の情報を置き換える。
 * セッション内のユーザー情報はログイン時のものなので、リクエストごとに最新の状態を確認する。
 */
public class AccountStateFilter extends OncePerRequestFilter {
    // 古いセッションが残っていても、別のアカウントでログインし直せるようにする
    private static final Set<String> PUBLIC_PATHS =
            Set.of("/api/auth/login", "/api/auth/register", "/api/auth/logout");

    private final UserDetailsService userDetailsService;
    private final SecurityContextRepository securityContextRepository;

    public AccountStateFilter(
            UserDetailsService userDetailsService, SecurityContextRepository securityContextRepository
    ) {
        this.userDetailsService = userDetailsService;
        this.securityContextRepository = securityContextRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return PUBLIC_PATHS.contains(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain chain
    ) throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        UserDetails latest = loadLatest(authentication);

        if (latest == null || latest.isAccountNonLocked()) {
            if (latest != null && !roles(latest).equals(roles((UserDetails) authentication.getPrincipal()))) {
                replaceUser(authentication, latest, request, response);
            }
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

    private UserDetails loadLatest(Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof UserDetails)) return null;

        return userDetailsService.loadUserByUsername(authentication.getName());
    }

    private static Set<String> roles(UserDetails user) {
        return user.getAuthorities().stream().map(GrantedAuthority::getAuthority).collect(Collectors.toSet());
    }

    private void replaceUser(
            Authentication current, UserDetails latest, HttpServletRequest request, HttpServletResponse response
    ) {
        var authentication = UsernamePasswordAuthenticationToken.authenticated(latest, null, latest.getAuthorities());
        authentication.setDetails(current.getDetails());

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }
}
