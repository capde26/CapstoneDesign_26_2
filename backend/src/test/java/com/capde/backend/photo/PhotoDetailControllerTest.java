package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.dto.PhotoDetailResponse;
import com.capde.backend.photo.dto.PhotoDownloadUrlResponse;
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

import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=test-issuer",
        "cognito.client-id=test-client-id",
        "AWS_REGION=ap-northeast-2",
        "S3_BUCKET_NAME=test-bucket"
})
@AutoConfigureMockMvc
class PhotoDetailControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PhotoDetailService photoDetailService;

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
                        "token_use", "access"));

        when(jwtDecoder.decode("test-token"))
                .thenReturn(jwt);
    }

    @Test
    void getPhotoDetailReturns200() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        when(photoDetailService.getPhotoDetail(
                eq("user-123"),
                eq("photo-123"))).thenReturn(
                        new PhotoDetailResponse(
                                "photo-123",
                                "https://example.com/image",
                                "user-123",
                                PhotoVisibility.PRIVATE,
                                "user-123",
                                "2026-10-09T00:00:00Z"));

        mockMvc.perform(
                get("/api/photos/photo-123")
                        .header("Authorization", "Bearer test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photoId").value("photo-123"))
                .andExpect(jsonPath("$.imageUrl").value("https://example.com/image"))
                .andExpect(jsonPath("$.folderId").value("user-123"))
                .andExpect(jsonPath("$.visibility").value("PRIVATE"))
                .andExpect(jsonPath("$.uploaderId").value("user-123"))
                .andExpect(jsonPath("$.createdAt").value("2026-10-09T00:00:00Z"));
    }

    @Test
    void getDownloadUrlReturns200() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        when(photoDetailService.getDownloadUrl(
                eq("user-123"),
                eq("photo-123"))).thenReturn(
                        new PhotoDownloadUrlResponse(
                                "photo-123",
                                "https://example.com/download"));

        mockMvc.perform(
                get("/api/photos/photo-123/download-url")
                        .header("Authorization", "Bearer test-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photoId").value("photo-123"))
                .andExpect(jsonPath("$.downloadUrl")
                        .value("https://example.com/download"));
    }

    @Test
    void privatePhotoAccessReturns403() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-456");

        when(photoDetailService.getPhotoDetail(
                eq("user-456"),
                eq("photo-123"))).thenThrow(
                        new PhotoAccessException(
                                HttpStatus.FORBIDDEN,
                                "이 사진에 접근할 권한이 없습니다."));

        mockMvc.perform(
                get("/api/photos/photo-123")
                        .header("Authorization", "Bearer test-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("이 사진에 접근할 권한이 없습니다."));
    }

    @Test
    void missingPhotoReturns404() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        when(photoDetailService.getPhotoDetail(
                eq("user-123"),
                eq("missing-photo"))).thenThrow(
                        new PhotoAccessException(
                                HttpStatus.NOT_FOUND,
                                "사진을 찾을 수 없습니다."));

        mockMvc.perform(
                get("/api/photos/missing-photo")
                        .header("Authorization", "Bearer test-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message")
                        .value("사진을 찾을 수 없습니다."));
    }

    @Test
    void getPhotoDetailWithoutTokenReturns401() throws Exception {
        mockMvc.perform(
                get("/api/photos/photo-123"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void privatePhotoDownloadReturns403() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-456");

        when(photoDetailService.getDownloadUrl(
                eq("user-456"),
                eq("photo-123"))).thenThrow(
                        new PhotoAccessException(
                                HttpStatus.FORBIDDEN,
                                "이 사진에 접근할 권한이 없습니다."));

        mockMvc.perform(
                get("/api/photos/photo-123/download-url")
                        .header("Authorization", "Bearer test-token"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message")
                        .value("이 사진에 접근할 권한이 없습니다."));
    }

}