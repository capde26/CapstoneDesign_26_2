package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.photo.dto.PhotoUploadPrepareRequest;
import com.capde.backend.photo.dto.PhotoUploadPrepareResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpStatus;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=test-issuer",
        "cognito.client-id=test-client-id",
        "AWS_REGION=ap-northeast-2",
        "S3_BUCKET_NAME=test-bucket"
})
@AutoConfigureMockMvc
class PhotoUploadControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PhotoUploadService photoUploadService;

    @MockitoBean
    CurrentUserProvider currentUserProvider;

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
                        "token_use", "access"
                )
        );

        when(jwtDecoder.decode("test-token"))
                .thenReturn(jwt);
    }

    @Test
    void prepareUploadReturns201() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        when(photoUploadService.prepareUpload(
                eq("user-123"),
                eq("user-123"),
                any(PhotoUploadPrepareRequest.class)
        )).thenReturn(
                new PhotoUploadPrepareResponse(
                        "photo-123",
                        "https://example.com/upload"
                )
        );

        mockMvc.perform(
                        post("/api/folders/user-123/photos/prepare")
                                .header("Authorization", "Bearer test-token")
                                .contentType("application/json")
                                .content("""
                                        {
                                          "visibility": "PRIVATE",
                                          "contentType": "image/jpeg",
                                          "size": 1024
                                        }
                                        """)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.photoId").value("photo-123"))
                .andExpect(jsonPath("$.uploadUrl")
                        .value("https://example.com/upload"));
    }

    @Test
    void invalidVisibilityReturns400() throws Exception {
        mockMvc.perform(
                        post("/api/folders/user-123/photos/prepare")
                                .header("Authorization", "Bearer test-token")
                                .contentType("application/json")
                                .content("""
                                        {
                                          "visibility": "PUBLIC",
                                          "contentType": "image/jpeg",
                                          "size": 1024
                                        }
                                        """)
                )
                .andExpect(status().isBadRequest());
    }

    @Test
    void anotherUsersFolderReturns403() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        when(photoUploadService.prepareUpload(
                eq("user-123"),
                eq("user-456"),
                any(PhotoUploadPrepareRequest.class)
        )).thenThrow(
                new PhotoUploadException(
                        HttpStatus.FORBIDDEN,
                        null,
                        "본인 폴더에만 사진을 업로드할 수 있습니다."
                )
        );

        mockMvc.perform(
                        post("/api/folders/user-456/photos/prepare")
                                .header("Authorization", "Bearer test-token")
                                .contentType("application/json")
                                .content("""
                                        {
                                          "visibility": "PRIVATE",
                                          "contentType": "image/jpeg",
                                          "size": 1024
                                        }
                                        """)
                )
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("본인 폴더에만 사진을 업로드할 수 있습니다."));
    }

    @Test
    void fileTooLargeReturns413() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        when(photoUploadService.prepareUpload(
                eq("user-123"),
                eq("user-123"),
                any(PhotoUploadPrepareRequest.class)
        )).thenThrow(
                new PhotoUploadException(
                        HttpStatus.CONTENT_TOO_LARGE,
                        null,
                        "파일 크기는 10MB 이하여야 합니다."
                )
        );

        mockMvc.perform(
                        post("/api/folders/user-123/photos/prepare")
                                .header("Authorization", "Bearer test-token")
                                .contentType("application/json")
                                .content("""
                                        {
                                          "visibility": "PRIVATE",
                                          "contentType": "image/jpeg",
                                          "size": 10485761
                                        }
                                        """)
                )
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.message")
                        .value("파일 크기는 10MB 이하여야 합니다."));
    }

    @Test
    void prepareUploadWithoutTokenReturns401() throws Exception {
        mockMvc.perform(
                        post("/api/folders/user-123/photos/prepare")
                                .contentType("application/json")
                                .content("""
                                        {
                                          "visibility": "PRIVATE",
                                          "contentType": "image/jpeg",
                                          "size": 1024
                                        }
                                        """)
                )
                .andExpect(status().isUnauthorized());
    }
}