package com.github.n_ry.backend.config;

import com.github.n_ry.backend.auth.filter.AccountStateFilter;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.annotation.web.configurers.SessionManagementConfigurer;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter;
import org.springframework.security.web.header.writers.frameoptions.XFrameOptionsHeaderWriter.XFrameOptionsMode;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.NegatedRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    private static final RequestMatcher BLUE_MAP =
            PathPatternRequestMatcher.withDefaults().matcher("/api/server/bluemap/**");

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            UserDetailsService userDetailsService,
            SecurityContextRepository securityContextRepository
    ) throws Exception{
        http
                .cors(Customizer.withDefaults())

                // 開発中はいったん無効化
                //.cors(AbstractHttpConfigurer::disable)
                .csrf(AbstractHttpConfigurer::disable)

                // ワールドの地図だけは、自分の画面の iframe に表示できるようにする。ほかは既定どおり禁止
                .headers(headers -> headers
                        .frameOptions(HeadersConfigurer.FrameOptionsConfig::disable)
                        .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                                BLUE_MAP, new XFrameOptionsHeaderWriter(XFrameOptionsMode.SAMEORIGIN)))
                        .addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                                new NegatedRequestMatcher(BLUE_MAP), new XFrameOptionsHeaderWriter(XFrameOptionsMode.DENY)))
                )

                .addFilterBefore(new AccountStateFilter(userDetailsService, securityContextRepository), AuthorizationFilter.class)

                .authorizeHttpRequests(auth ->
                        auth.requestMatchers(
                                        "/api/auth/login",
                                        "/api/auth/register",
                                        "/api/auth/logout"
                                ).permitAll()

                                // Admin以上
                                .requestMatchers("/api/user/**").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.DELETE, "/api/server/files/**").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.DELETE, "/api/server/backups/**").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.POST, "/api/server/backups/*/restore").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.POST, "/api/server/datapacks").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.PUT, "/api/server/datapacks/**").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.DELETE, "/api/server/datapacks/**").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.POST, "/api/server/plugins").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.POST, "/api/server/plugins/catalog/install").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.POST, "/api/server/version/**").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.DELETE, "/api/server/version/**").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.DELETE, "/api/server/plugins/**").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.POST, "/api/server/changes/merge", "/api/server/changes/*/revert").hasRole("ADMIN")
                                .requestMatchers(HttpMethod.POST, "/api/server/overrides/*/review", "/api/server/overrides/*/apply").hasRole("ADMIN")

                                // Moderator以上
                                .requestMatchers(HttpMethod.POST, "/api/server/backups", "/api/server/exports").hasRole("MODERATOR")
                                .requestMatchers(HttpMethod.POST, "/api/server/changes/*/review", "/api/server/changes/*/check").hasRole("MODERATOR")
                                .requestMatchers("/api/server/plugins/catalog/**").hasRole("MODERATOR")
                                .requestMatchers("/api/server/version/plan").hasRole("MODERATOR")
                                .requestMatchers(
                                        "/api/server/start",
                                        "/api/server/stop",
                                        "/api/server/command",
                                        "/api/server/backups/*/file",
                                        "/api/server/datapacks/*/file",
                                        "/api/server/plugins/*/file",
                                        "/api/server/exports/*/file",
                                        "/api/server/files/content",
                                        "/api/server/files/download",
                                        "/api/server/files/upload"
                                ).hasRole("MODERATOR")

                                // User以上
                                .anyRequest().authenticated()

                )
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(logout -> logout
                        .logoutUrl("/api/auth/logout")
                        .logoutSuccessHandler((request, response, authentication) -> {
                            response.setStatus(
                                    HttpServletResponse.SC_NO_CONTENT
                            );
                        })
                        .invalidateHttpSession(true)
                        .clearAuthentication(true)
                        .deleteCookies("JSESSIONID")
                )
                .sessionManagement(session -> session
                        .sessionFixation(SessionManagementConfigurer.SessionFixationConfigurer::changeSessionId)
                );


        return http.build();
    }

    @Bean
    public SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration configuration) throws Exception {
        return configuration.getAuthenticationManager();
    }

    @Bean
    public AuthenticationProvider authenticationProvider(
            UserDetailsService userDetailsService,
            PasswordEncoder passwordEncoder
    ) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(userDetailsService);

        provider.setPasswordEncoder(passwordEncoder);

        return provider;
    }

    @Bean
    public RoleHierarchy roleHierarchy(){
        String hierarchy = "ROLE_ADMIN > ROLE_MODERATOR \n ROLE_MODERATOR > ROLE_GUEST";
        return RoleHierarchyImpl.fromHierarchy(hierarchy);
    }

    @Bean
    public PasswordEncoder passwordEncoder(){
        return new BCryptPasswordEncoder();
    }
}
