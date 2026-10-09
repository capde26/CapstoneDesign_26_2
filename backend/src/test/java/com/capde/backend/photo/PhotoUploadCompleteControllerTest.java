package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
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
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=test-issuer",
        "cognito.client-id=test-client-id",
        "AWS_REGION=ap-northeast-2",
        "S3_BUCKET_NAME=test-photo-bucket",
        "DYNAMODB_FOLDERS_TABLE_NAME=test-folder-table",
        "DYNAMODB_PHOTOS_TABLE_NAME=test-photo-table"
})
@AutoConfigureMockMvc
class PhotoUploadCompleteControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    PhotoUploadCompleteService photoUploadCompleteService;

    @MockitoBean
    CurrentUserProvider currentUserProvider;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() {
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
    void completeUploadReturns200() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        doNothing()
                .when(photoUploadCompleteService)
                .completeUpload(
                        eq("user-123"),
                        eq("photo-123")
                );

        mockMvc.perform(
                        post("/api/photos/photo-123/complete")
                                .header(
                                        "Authorization",
                                        "Bearer test-token"
                                )
                )
                .andExpect(status().isOk());
    }

    @Test
    void otherUserReturns403() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-456");

        doThrow(
                new PhotoUploadCompleteException(
                        HttpStatus.FORBIDDEN,
                        null,
                        "이 사진의 업로드를 완료할 권한이 없습니다."
                )
        )
                .when(photoUploadCompleteService)
                .completeUpload(
                        eq("user-456"),
                        eq("photo-123")
                );

        mockMvc.perform(
                        post("/api/photos/photo-123/complete")
                                .header(
                                        "Authorization",
                                        "Bearer test-token"
                                )
                )
                .andExpect(status().isForbidden())
                .andExpect(
                        jsonPath("$.message")
                                .value("이 사진의 업로드를 완료할 권한이 없습니다.")
                );
    }

    @Test
    void missingPhotoReturns404() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        doThrow(
                new PhotoUploadCompleteException(
                        HttpStatus.NOT_FOUND,
                        null,
                        "사진을 찾을 수 없습니다."
                )
        )
                .when(photoUploadCompleteService)
                .completeUpload(
                        eq("user-123"),
                        eq("photo-123")
                );

        mockMvc.perform(
                        post("/api/photos/photo-123/complete")
                                .header(
                                        "Authorization",
                                        "Bearer test-token"
                                )
                )
                .andExpect(status().isNotFound())
                .andExpect(
                        jsonPath("$.message")
                                .value("사진을 찾을 수 없습니다.")
                );
    }

    @Test
    void alreadyReadyPhotoReturns409() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        doThrow(
                new PhotoUploadCompleteException(
                        HttpStatus.CONFLICT,
                        null,
                        "이미 업로드 완료된 사진입니다."
                )
        )
                .when(photoUploadCompleteService)
                .completeUpload(
                        eq("user-123"),
                        eq("photo-123")
                );

        mockMvc.perform(
                        post("/api/photos/photo-123/complete")
                                .header(
                                        "Authorization",
                                        "Bearer test-token"
                                )
                )
                .andExpect(status().isConflict())
                .andExpect(
                        jsonPath("$.message")
                                .value("이미 업로드 완료된 사진입니다.")
                );
    }

    @Test
    void uploadNotCompletedReturns400WithCode() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        doThrow(
                new PhotoUploadCompleteException(
                        HttpStatus.BAD_REQUEST,
                        "UPLOAD_NOT_COMPLETED",
                        "업로드가 완료되지 않았거나 파일 검증에 실패했습니다."
                )
        )
                .when(photoUploadCompleteService)
                .completeUpload(
                        eq("user-123"),
                        eq("photo-123")
                );

        mockMvc.perform(
                        post("/api/photos/photo-123/complete")
                                .header(
                                        "Authorization",
                                        "Bearer test-token"
                                )
                )
                .andExpect(status().isBadRequest())
                .andExpect(
                        jsonPath("$.code")
                                .value("UPLOAD_NOT_COMPLETED")
                )
                .andExpect(
                        jsonPath("$.message")
                                .value("업로드가 완료되지 않았거나 파일 검증에 실패했습니다.")
                );
    }

    @Test
    void fileTooLargeReturns413() throws Exception {
        when(currentUserProvider.getCurrentUserId())
                .thenReturn("user-123");

        doThrow(
                new PhotoUploadCompleteException(
                        HttpStatus.CONTENT_TOO_LARGE,
                        null,
                        "업로드 파일 크기는 10MB를 초과할 수 없습니다."
                )
        )
                .when(photoUploadCompleteService)
                .completeUpload(
                        eq("user-123"),
                        eq("photo-123")
                );

        mockMvc.perform(
                        post("/api/photos/photo-123/complete")
                                .header(
                                        "Authorization",
                                        "Bearer test-token"
                                )
                )
                .andExpect(status().isContentTooLarge())
                .andExpect(
                        jsonPath("$.message")
                                .value("업로드 파일 크기는 10MB를 초과할 수 없습니다.")
                );
    }

    @Test
    void completeUploadWithoutTokenReturns401() throws Exception {
        mockMvc.perform(
                        post("/api/photos/photo-123/complete")
                )
                .andExpect(status().isUnauthorized());
    }
}