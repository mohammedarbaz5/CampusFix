package com.campusfix;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Instant;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;
import org.springframework.web.filter.OncePerRequestFilter;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder encoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, SessionService sessions, AuthService auth, AuditLog audit,
                                 @Value("${campus.frontend}") String origin,
                                 @Value("${campus.google-id}") String googleId,
                                 @Value("${campus.google-secret}") String googleSecret) throws Exception {
        var cors = new CorsConfiguration();
        cors.setAllowedOrigins(List.of(origin));
        cors.setAllowCredentials(true);
        cors.setAllowedMethods(List.of("GET","POST","PATCH","PUT","DELETE","OPTIONS"));
        cors.setAllowedHeaders(List.of("Authorization","Content-Type","X-CampusFix"));
        var source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);

        http.cors(c -> c.configurationSource(source))
            // ApiFilter requires a non-simple header on every API mutation, including cookie refresh.
            .csrf(c -> c.ignoringRequestMatchers("/api/v1/**"))
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .formLogin(f -> f.disable()).httpBasic(b -> b.disable()).logout(l -> l.disable())
            .requestCache(c -> c.disable())
            .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) -> ApiError.security(res,401))
                .accessDeniedHandler((req,res,ex) -> ApiError.security(res,403)))
            .authorizeHttpRequests(a -> a
                .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.ASYNC).permitAll()
                .requestMatchers(HttpMethod.GET, "/api/v1/auth/providers", "/api/v1/auth/password-policy", "/api/v1/auth/academic-departments").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login","/api/v1/auth/register",
                    "/api/v1/account-requests","/api/v1/auth/refresh","/api/v1/auth/logout",
                    "/api/v1/auth/forgot-password","/api/v1/auth/reset-password",
                    "/api/v1/invitations/lookup","/api/v1/invitations/accept","/api/v1/invitations/reject").permitAll()
                .requestMatchers("/oauth2/authorization/google","/login/oauth2/code/google").permitAll()
                .requestMatchers("/api/v1/admin/account-requests/**").hasRole("SUPER_ADMIN")
                .requestMatchers(HttpMethod.GET, "/api/v1/predict-lite/**").hasAnyRole("ADMIN","SUPER_ADMIN","STAFF","MAINTENANCE_STAFF","DEPARTMENT_STAFF")
                .requestMatchers("/api/v1/predict-lite/**").hasAnyRole("ADMIN","SUPER_ADMIN")
                .requestMatchers("/api/v1/admin/**").hasAnyRole("ADMIN","SUPER_ADMIN")
                .requestMatchers(HttpMethod.POST, "/api/v1/complaints","/api/v1/complaints/check-duplicate","/api/v1/complaints/check-duplicates","/api/v1/evidence").hasRole("STUDENT")
                .requestMatchers("/api/v1/complaints/*/support","/api/v1/complaints/supported").hasRole("STUDENT")
                .requestMatchers("/api/v1/**").authenticated()
                .anyRequest().denyAll())
            .addFilterBefore(new ApiFilter(sessions), UsernamePasswordAuthenticationFilter.class);

        if (!googleId.isBlank() && !googleSecret.isBlank()) {
            var google = CommonOAuth2Provider.GOOGLE.getBuilder("google")
                .clientId(googleId).clientSecret(googleSecret).build();
            http.oauth2Login(o -> o.clientRegistrationRepository(new InMemoryClientRegistrationRepository(google))
                .successHandler((req, res, principal) -> {
                    try {
                        var login = auth.google((OidcUser) principal.getPrincipal());
                        res.addHeader(HttpHeaders.SET_COOKIE, login.cookie().toString());
                        res.sendRedirect(origin + "/auth/callback");
                    } catch (RuntimeException failure) {
                        audit.failure("GOOGLE_DENIED", null);
                        res.sendRedirect(origin + "/login?oauth=failed");
                    } finally {
                        if (req.getSession(false) != null) req.getSession(false).invalidate();
                    }
                })
                .failureHandler((req,res,ex) -> {
                    audit.failure("GOOGLE_FAILED", null);
                    res.sendRedirect(origin + "/login?oauth=failed");
                }));
        }
        return http.build();
    }

    private static class ApiFilter extends OncePerRequestFilter {
        private final SessionService sessions;
        private final Map<String, Integer> counts = new HashMap<>();
        private long window = 0;

        ApiFilter(SessionService sessions) { this.sessions = sessions; }

        // Bound per-process login and recovery traffic without trusting client-supplied forward headers.
        private synchronized boolean limited(HttpServletRequest request) {
            String path = request.getRequestURI();
            boolean submission = path.equals("/api/v1/account-requests");
            boolean similarity=path.startsWith("/api/v1/complaints/check-duplicate");
            if ((!submission && !similarity && !path.startsWith("/api/v1/auth/") && !path.startsWith("/api/v1/invitations/")) || !request.getMethod().equals("POST")
                || path.endsWith("/refresh") || path.endsWith("/logout")) return false;
            long minute = Instant.now().getEpochSecond() / 60;
            if (minute != window) { counts.clear(); window = minute; }
            String key = request.getRemoteAddr() + ":" + path;
            if (counts.size() >= 10000 && !counts.containsKey(key)) return true;
            return counts.merge(key, 1, Integer::sum) > (submission || path.endsWith("/forgot-password") ? 5 : 30);
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            if (request.getDispatcherType() == DispatcherType.REQUEST) {
                if (!Set.of("GET","HEAD","OPTIONS").contains(request.getMethod())
                        && !"1".equals(request.getHeader("X-CampusFix"))) {
                    ApiError.security(response,403);
                    return;
                }
                if (limited(request)) {
                    response.setStatus(429);
                    response.setContentType("application/json");
                    response.getWriter().write("{\"message\":\"Too many attempts. Retry in a minute.\"}");
                    return;
                }
                String auth = request.getHeader(HttpHeaders.AUTHORIZATION);
                if (auth != null && auth.startsWith("Bearer ")) {
                    sessions.authenticate(auth.substring(7)).ifPresent(user -> {
                        var authority = new SimpleGrantedAuthority("ROLE_" + user.role);
                        var principal = UsernamePasswordAuthenticationToken.authenticated(user, null, List.of(authority));
                        SecurityContextHolder.getContext().setAuthentication(principal);
                    });
                }
            }
            chain.doFilter(request, response);
        }
    }
}
