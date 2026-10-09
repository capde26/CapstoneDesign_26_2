package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.dto.PhotoListItemResponse;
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
import java.util.List;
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
class PhotoListControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PhotoListService photoListService;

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
    void getFolderPhotosReturns200() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        when(photoListService.getFolderPhotos(
                eq("user-123"),
                eq("user-123")
        )).thenReturn(
                List.of(
                        new PhotoListItemResponse(
                                "photo-123",
                                "https://example.com/image",
                                PhotoVisibility.PRIVATE,
                                "2026-10-09T00:00:00Z"
                        )
                )
        );

        mockMvc.perform(
                        get("/api/folders/user-123/photos")
                                .header("Authorization", "Bearer test-token")
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.photos[0].photoId")
                        .value("photo-123"))
                .andExpect(jsonPath("$.photos[0].thumbnailUrl")
                        .value("https://example.com/image"))
                .andExpect(jsonPath("$.photos[0].visibility")
                        .value("PRIVATE"))
                .andExpect(jsonPath("$.photos[0].createdAt")
                        .value("2026-10-09T00:00:00Z"));
    }

    @Test
    void missingFolderReturns404() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        when(photoListService.getFolderPhotos(
                eq("user-123"),
                eq("missing-folder")
        )).thenThrow(
                new PhotoListException(
                        HttpStatus.NOT_FOUND,
                        "폴더를 찾을 수 없습니다."
                )
        );

        mockMvc.perform(
                        get("/api/folders/missing-folder/photos")
                                .header("Authorization", "Bearer test-token")
                )
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message")
                        .value("폴더를 찾을 수 없습니다."));
    }

    @Test
    void getFolderPhotosWithoutTokenReturns401() throws Exception {
        mockMvc.perform(
                        get("/api/folders/user-123/photos")
                )
                .andExpect(status().isUnauthorized());
    }
}