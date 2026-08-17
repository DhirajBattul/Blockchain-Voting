package com.dhiraj.blockchain_voting.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;

import java.util.List;

/**
 * CorsConfig — allows the React frontend to call the Spring Boot API.
 *
 * Without this, every API call from the browser is blocked with:
 *   "Access to XMLHttpRequest blocked by CORS policy"
 *
 * Allowed origins are driven by app.cors.allowed-origins in properties:
 *   dev  → http://localhost:5173 (Vite default port)
 *   prod → https://your-domain.com
 *
 * The wildcard "*" is intentionally NOT used so credentials (cookies,
 * Authorization headers) work correctly.
 */
@Configuration
public class CorsConfig {

    @Value("${app.cors.allowed-origins:http://localhost:5173,http://localhost:3000}")
    private List<String> allowedOrigins;

    @Bean
    public CorsFilter corsFilter() {
        CorsConfiguration config = new CorsConfiguration();

        // React dev server origins
        config.setAllowedOrigins(allowedOrigins);

        // Methods the frontend will use
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));

        // Headers the frontend sends — Authorization is critical for JWT
        config.setAllowedHeaders(List.of(
                "Authorization",
                "Content-Type",
                "Accept",
                "Origin",
                "X-Requested-With"
        ));

        // Allow Authorization header to be read by the frontend
        config.setExposedHeaders(List.of("Authorization"));

        // Allow credentials (needed for Authorization header to work)
        config.setAllowCredentials(true);

        // Cache preflight response for 1 hour — reduces OPTIONS requests
        config.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);

        return new CorsFilter(source);
    }
}