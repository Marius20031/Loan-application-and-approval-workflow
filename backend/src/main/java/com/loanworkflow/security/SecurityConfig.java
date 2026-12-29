package com.loanworkflow.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;

/**
 * Who may call what. Signing in starts a session (a cookie); every other endpoint needs it,
 * and the role decides which loan operations are allowed (see the table in docs/api-contract.md).
 */
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
                // The cookie is SameSite=Strict, so cross-site requests cannot use it
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(unauthorized())
                        .accessDeniedHandler(forbidden()))
                .authorizeHttpRequests(a -> a
                        // Spring sends errors (for example "loan not found") to /error; it must stay reachable
                        .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/login", "/register").permitAll()
                        .requestMatchers(HttpMethod.GET, "/me").authenticated()
                        .requestMatchers(HttpMethod.POST, "/logout").authenticated()
                        .requestMatchers(HttpMethod.POST, "/loans").hasRole("APPLICANT")
                        .requestMatchers(HttpMethod.GET, "/loans", "/loans/*", "/loans/*/history", "/loans/*/schedule",
                                "/loans/*/payments", "/loans/*/files", "/loans/*/files/*")
                                .authenticated()
                        .requestMatchers(HttpMethod.POST, "/loans/*/files").hasRole("APPLICANT")
                        .requestMatchers(HttpMethod.POST, "/loans/*/files/*/accept", "/loans/*/files/*/reject")
                                .hasRole("OFFICER")
                        .requestMatchers(HttpMethod.POST, "/loans/*/documents", "/loans/*/score").hasRole("OFFICER")
                        .requestMatchers(HttpMethod.POST, "/loans/*/payments").hasRole("APPLICANT")
                        .requestMatchers(HttpMethod.POST, "/loans/*/disburse").hasAnyRole("OFFICER", "APPROVER")
                        .requestMatchers(HttpMethod.POST, "/loans/*/approve", "/loans/*/reject").hasRole("APPROVER")
                        .anyRequest().denyAll())
                .cors(Customizer.withDefaults());
        return http.build();
    }

    private AuthenticationEntryPoint unauthorized() {
        return (request, response, e) -> writeError(response, HttpStatus.UNAUTHORIZED, "Sign in first.");
    }

    private AccessDeniedHandler forbidden() {
        return (request, response, e) ->
                writeError(response, HttpStatus.FORBIDDEN, "Your role is not allowed to do this.");
    }

    private static void writeError(jakarta.servlet.http.HttpServletResponse response, HttpStatus status,
                                   String message) throws java.io.IOException {
        response.setStatus(status.value());
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"" + message + "\"}");
    }
}
