package com.edutrack.api_gateway.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.cloud.gateway.route.builder.RouteLocatorBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.reactive.CorsWebFilter;
import org.springframework.web.cors.reactive.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

@Configuration
public class GatewayConfig {

    @Value("${CORS_ALLOWED_ORIGINS:http://localhost:5173}")
    private String corsAllowedOrigins;

    @Bean
    public RouteLocator customRouteLocator(RouteLocatorBuilder builder) {
        return builder.routes()
                .route("user-service-auth", r -> r.path("/api/auth/**")
                        .uri("lb://user-service"))
                .route("user-service-users", r -> r.path("/api/users/**")
                        .uri("lb://user-service"))
                .route("activity-service-activities", r -> r.path("/api/activities/**")
                        .uri("lb://activity-service"))
                .route("activity-service-files", r -> r.path("/api/files/**")
                        .uri("lb://activity-service"))
                .build();
    }

    @Bean
    public CorsWebFilter corsWebFilter() {
        List<String> origins = Arrays.stream(corsAllowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        if (origins.isEmpty()) {
            origins = List.of("http://localhost:5173");
        }

        CorsConfiguration corsConfig = new CorsConfiguration();
        if (origins.contains("*")) {
            corsConfig.setAllowedOriginPatterns(origins);
        } else {
            corsConfig.setAllowedOrigins(origins);
        }
        corsConfig.setAllowedMethods(Arrays.asList("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        corsConfig.setAllowedHeaders(Arrays.asList("*"));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", corsConfig);

        return new CorsWebFilter(source);
    }
}
