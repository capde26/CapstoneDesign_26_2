package com.capde.backend.config;

import com.capde.backend.auth.CognitoJwtValidator;
import com.capde.backend.common.logging.AccessDecisionLogger;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtDecoders;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;

import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;
import java.util.Arrays;

@Configuration
public class SecurityConfig {

        @Value("${spring.security.oauth2.resourceserver.jwt.issuer-uri}")
        private String issuerUri;

        @Value("${cognito.client-id}")
        private String clientId;

        @Value("${CORS_ALLOWED_ORIGINS:http://localhost:5500}")
        private String allowedOrigins;

        @Bean
        public SecurityFilterChain securityFilterChain(
                        HttpSecurity http,
                        AccessDecisionLogger accessDecisionLogger) throws Exception {

                BearerTokenAuthenticationEntryPoint defaultEntryPoint = new BearerTokenAuthenticationEntryPoint();

                http
                                .csrf(csrf -> csrf.disable())
                                .cors(Customizer.withDefaults())
                                .sessionManagement(session -> session
                                                .sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                                .authorizeHttpRequests(auth -> auth
                                                .requestMatchers("/health").permitAll()
                                                .requestMatchers("/api/**").authenticated()
                                                .anyRequest().permitAll())
                                .oauth2ResourceServer(oauth2 -> oauth2
                                                .authenticationEntryPoint((request, response, exception) -> {

                                                        if (request.getRequestURI().startsWith(
                                                                        request.getContextPath() + "/api/")) {

                                                                accessDecisionLogger.log(
                                                                                null,
                                                                                null,
                                                                                null,
                                                                                null,
                                                                                "DENY",
                                                                                "UNAUTHENTICATED");
                                                        }

                                                        defaultEntryPoint.commence(
                                                                        request,
                                                                        response,
                                                                        exception);
                                                })
                                                .jwt(Customizer.withDefaults()));

                return http.build();
        }

        @Bean
        public CorsConfigurationSource corsConfigurationSource() {
                CorsConfiguration configuration = new CorsConfiguration();

                configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                                .map(String::trim).filter(origin -> !origin.isEmpty()).toList());
                configuration.setAllowedMethods(List.of(
                                "GET",
                                "POST",
                                "PATCH",
                                "DELETE",
                                "OPTIONS"));
                configuration.setAllowedHeaders(List.of(
                                "Authorization",
                                "Content-Type"));

                UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();

                source.registerCorsConfiguration("/**", configuration);

                return source;
        }

        @Bean
        public JwtDecoder jwtDecoder() {
                NimbusJwtDecoder decoder = (NimbusJwtDecoder) JwtDecoders.fromIssuerLocation(issuerUri);

                OAuth2TokenValidator<Jwt> issuerValidator = JwtValidators.createDefaultWithIssuer(issuerUri);

                OAuth2TokenValidator<Jwt> cognitoValidator = new CognitoJwtValidator(clientId);

                decoder.setJwtValidator(
                                new DelegatingOAuth2TokenValidator<>(
                                                issuerValidator,
                                                cognitoValidator));

                return decoder;
        }
}
