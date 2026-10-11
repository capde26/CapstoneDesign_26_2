package com.capde.backend.photo;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=test-issuer",
        "cognito.client-id=test-client-id",
        "AWS_REGION=ap-northeast-2",
        "S3_BUCKET_NAME=test-bucket"
})
@AutoConfigureMockMvc
class PhotoDeleteControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PhotoDeleteService photoDeleteService;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @BeforeEach
    void setUpAuthentication() {
        Jwt jwt = new Jwt(
                "test-token",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                Map.of(
                        "sub", "user-123",
                        "client_id", "test-client-id",
                        "token_use", "access"));

        org.mockito.Mockito.when(jwtDecoder.decode("test-token"))
                .thenReturn(jwt);
    }

    @Test
    void authenticatedUserCanDeletePhoto() throws Exception {
        mockMvc.perform(
                delete("/api/photos/photo-123")
                        .header("Authorization", "Bearer test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message")
                        .value("사진이 삭제되었습니다."));

        verify(photoDeleteService)
                .deletePhoto(
                        "user-123",
                        "photo-123");
    }

    @Test
    void unauthenticatedUserGets401() throws Exception {
        mockMvc.perform(
                delete("/api/photos/photo-123"))
                .andExpect(status().isUnauthorized());
    }
}