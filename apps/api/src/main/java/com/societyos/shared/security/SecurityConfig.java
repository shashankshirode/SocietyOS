package com.societyos.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.context.properties.bind.Bindable;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final ObjectProvider<JwtAuthenticationFilter> jwtAuthenticationFilterProvider;
    private final ObjectProvider<SecurityRateLimitFilter> rateLimitFilterProvider;
    private final ObjectMapper objectMapper;
    private final Environment environment;

    public SecurityConfig(
            ObjectProvider<JwtAuthenticationFilter> jwtAuthenticationFilterProvider,
            ObjectProvider<SecurityRateLimitFilter> rateLimitFilterProvider,
            ObjectMapper objectMapper,
            Environment environment) {
        this.jwtAuthenticationFilterProvider = jwtAuthenticationFilterProvider;
        this.rateLimitFilterProvider = rateLimitFilterProvider;
        this.objectMapper = objectMapper;
        this.environment = environment;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .headers(headers -> headers
                .frameOptions(frame -> frame.deny())
                .contentTypeOptions(contentType -> {})
                .referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.NO_REFERRER))
                .contentSecurityPolicy(csp -> csp.policyDirectives("default-src 'none'; frame-ancestors 'none'"))
                .cacheControl(cache -> {})
            )
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.GET, "/api/v1/public/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/public/societies/register-request").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/otp/request", "/api/v1/auth/otp/resend").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/otp/verify").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/refresh", "/api/v1/auth/refresh-token").permitAll()
                .requestMatchers(
                    HttpMethod.POST,
                    "/api/v1/auth/register",
                    "/api/v1/auth/residents/register",
                    "/api/v1/auth/resident-invitations/accept"
                ).permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/auth/login").permitAll()
                .requestMatchers(HttpMethod.POST, "/api/v1/hardware/webhooks/**").permitAll()
                .requestMatchers("/internal/actuator/health", "/internal/actuator/info").permitAll()
                .requestMatchers("/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .anyRequest().authenticated()
            )
            .exceptionHandling(ex -> ex
                .authenticationEntryPoint((request, response, _) -> {
                    response.setStatus(401);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    var body = ApiResponse.error(
                        ApiResponse.ApiError.of("AUTHENTICATION_REQUIRED", "Authentication required"),
                        ApiConstants.extractTraceId(request)
                    );
                    response.getWriter().write(objectMapper.writeValueAsString(body));
                })
                .accessDeniedHandler((request, response, _) -> {
                    response.setStatus(403);
                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                    var body = ApiResponse.error(
                        ApiResponse.ApiError.of("PERMISSION_DENIED", "Access denied"),
                        ApiConstants.extractTraceId(request)
                    );
                    response.getWriter().write(objectMapper.writeValueAsString(body));
                })
            );

        SecurityRateLimitFilter rateLimitFilter = rateLimitFilterProvider.getIfAvailable();
        if (rateLimitFilter != null) {
            http.addFilterBefore(rateLimitFilter, UsernamePasswordAuthenticationFilter.class);
        }

        JwtAuthenticationFilter jwtFilter = jwtAuthenticationFilterProvider.getIfAvailable();
        if (jwtFilter != null) {
            http.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        }

        return http.build();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        List<String> configuredOrigins = Binder.get(environment)
            .bind("cors.allowed-origins", Bindable.listOf(String.class))
            .orElseGet(() -> List.of(
                "http://localhost:8081",
                "http://localhost:5173",
                "http://localhost:4173",
                "http://localhost:3000",
                "http://localhost:19000",
                "http://localhost:19006",
                "exp://localhost:8081"
            ));
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(configuredOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(
            "Authorization",
            "Content-Type",
            "Accept",
            ApiConstants.HEADER_CORRELATION_ID,
            "X-Client-App",
            "X-Client-Version",
            ApiConstants.HEADER_SOCIETY_ID,
            ApiConstants.HEADER_UNIT_ID,
            ApiConstants.HEADER_ACTOR_ROLE,
            "X-Resident-Profile-Id",
            "Accept-Language",
            "X-Timezone",
            ApiConstants.HEADER_IDEMPOTENCY_KEY,
            "X-Hardware-Signature",
            "X-Hardware-Api-Key"
        ));
        config.setExposedHeaders(List.of(ApiConstants.HEADER_CORRELATION_ID));
        config.setAllowCredentials(false);
        config.setMaxAge(3600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
