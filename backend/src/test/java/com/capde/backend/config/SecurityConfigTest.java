package com.capde.backend.config;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.Map;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@SpringBootTest(properties = {
                "spring.security.oauth2.resourceserver.jwt.issuer-uri=test-issuer",
                "cognito.client-id=test-client-id",
                "CORS_ALLOWED_ORIGINS=http://localhost:5500,https://test.cloudfront.net"
})
@AutoConfigureMockMvc
@Import(SecurityConfigTest.TestController.class)
class SecurityConfigTest {

        @Autowired
        MockMvc mockMvc;

        @MockitoBean
        JwtDecoder jwtDecoder;

        @RestController
        static class TestController {

                @GetMapping("/api/test")
                String test() {
                        return "OK";
                }
        }

        @Test
        void healthIsAccessibleWithoutToken() throws Exception {
                mockMvc.perform(get("/health"))
                                .andExpect(status().isOk());
        }

        @Test
        void protectedApiWithoutTokenReturns401() throws Exception {
                mockMvc.perform(get("/api/test"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void protectedApiWithValidTokenReturns200() throws Exception {
                Jwt jwt = new Jwt(
                                "valid-token",
                                Instant.now(),
                                Instant.now().plusSeconds(300),
                                Map.of("alg", "RS256"),
                                Map.of(
                                                "sub", "user-123",
                                                "client_id", "test-client-id",
                                                "token_use", "access"));

                when(jwtDecoder.decode("valid-token")).thenReturn(jwt);

                mockMvc.perform(
                                get("/api/test")
                                                .header("Authorization", "Bearer valid-token"))
                                .andExpect(status().isOk());
        }

        @Test
        void protectedApiWithInvalidTokenReturns401() throws Exception {
                when(jwtDecoder.decode(anyString()))
                                .thenThrow(new BadJwtException("invalid token"));

                mockMvc.perform(
                                get("/api/test")
                                                .header("Authorization", "Bearer invalid-token"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void protectedApiWithExpiredTokenReturns401() throws Exception {
                when(jwtDecoder.decode("expired-token"))
                                .thenThrow(new BadJwtException("token expired"));

                mockMvc.perform(
                                get("/api/test")
                                                .header("Authorization", "Bearer expired-token"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void protectedApiWithTamperedTokenReturns401() throws Exception {
                when(jwtDecoder.decode("tampered-token"))
                                .thenThrow(new BadJwtException("invalid signature"));

                mockMvc.perform(
                                get("/api/test")
                                                .header("Authorization", "Bearer tampered-token"))
                                .andExpect(status().isUnauthorized());
        }

        @Test
        void corsPreflightFromFrontendOriginIsAllowed() throws Exception {
                mockMvc.perform(
                                options("/api/test")
                                                .header("Origin", "http://localhost:5500")
                                                .header("Access-Control-Request-Method", "GET")
                                                .header("Access-Control-Request-Headers", "Authorization"))
                                .andExpect(status().isOk())
                                .andExpect(header().string(
                                                "Access-Control-Allow-Origin",
                                                "http://localhost:5500"));
        }

        @Test
        void corsPreflightFromUnknownOriginIsRejected() throws Exception {
                mockMvc.perform(
                                options("/api/test")
                                                .header("Origin", "http://localhost:3000")
                                                .header("Access-Control-Request-Method", "GET")
                                                .header("Access-Control-Request-Headers", "Authorization"))
                                .andExpect(status().isForbidden());
        }

        @Test
        void hostedOriginCanCallProtectedApiWithValidToken() throws Exception {
                Jwt jwt = new Jwt("valid-token", Instant.now(), Instant.now().plusSeconds(300),
                                Map.of("alg", "RS256"), Map.of("sub", "user-123"));
                when(jwtDecoder.decode("valid-token")).thenReturn(jwt);
                mockMvc.perform(get("/api/test")
                                .header("Origin", "https://test.cloudfront.net")
                                .header("Authorization", "Bearer valid-token"))
                                .andExpect(status().isOk())
                                .andExpect(header().string("Access-Control-Allow-Origin", "https://test.cloudfront.net"));
        }

        @Test
        void hostedOriginDoesNotBypassAuthentication() throws Exception {
                mockMvc.perform(get("/api/test").header("Origin", "https://test.cloudfront.net"))
                                .andExpect(status().isUnauthorized());
        }
}
