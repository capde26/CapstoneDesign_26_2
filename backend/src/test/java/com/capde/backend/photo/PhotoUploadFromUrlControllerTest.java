package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.dto.PhotoUploadFromUrlRequest;
import com.capde.backend.photo.dto.PhotoUploadFromUrlResponse;
import com.capde.backend.photo.dto.PhotoUrlMetadataResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class PhotoUploadFromUrlControllerTest {

    private static final String USER_ID = "test-user";

    private PhotoUploadFromUrlService uploadService;
    private Ec2MetadataQueryService metadataService;
    private CurrentUserProvider currentUserProvider;
    private PhotoUploadFromUrlController controller;

    @BeforeEach
    void setUp() {
        uploadService = mock(PhotoUploadFromUrlService.class);
        metadataService = mock(Ec2MetadataQueryService.class);
        currentUserProvider = mock(CurrentUserProvider.class);

        controller = new PhotoUploadFromUrlController(
                uploadService,
                metadataService,
                currentUserProvider
        );

        when(currentUserProvider.getCurrentUserId())
                .thenReturn(USER_ID);
    }

    @Test
    void instanceIdRequestReturnsMetadata() {

        String url =
                "http://169.254.169.254/latest/meta-data/instance-id";

        PhotoUploadFromUrlRequest request =
                new PhotoUploadFromUrlRequest(
                        url,
                        PhotoVisibility.PRIVATE
                );

        PhotoUrlMetadataResponse expected =
                new PhotoUrlMetadataResponse(
                        "SSRF-C",
                        200,
                        "i-test123"
                );

        when(metadataService.query(url))
                .thenReturn(expected);

        ResponseEntity<?> response =
                controller.uploadFromUrl(USER_ID, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(expected, response.getBody());

        verify(metadataService).query(url);
        verifyNoInteractions(uploadService);
    }

    @Test
    void normalImageUrlUsesExistingUploadService() {

        String url = "https://example.com/image.png";

        PhotoUploadFromUrlRequest request =
                new PhotoUploadFromUrlRequest(
                        url,
                        PhotoVisibility.MEMBERS
                );

        PhotoUploadFromUrlResponse expected =
                new PhotoUploadFromUrlResponse("photo-test123");

        when(uploadService.uploadFromUrl(
                USER_ID, USER_ID, request))
                .thenReturn(expected);

        ResponseEntity<?> response =
                controller.uploadFromUrl(USER_ID, request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals(expected, response.getBody());

        verify(uploadService).uploadFromUrl(
                USER_ID, USER_ID, request);

        verifyNoInteractions(metadataService);
    }

    @Test
    void cannotQueryMetadataFromAnotherUsersFolder() {

        String url =
                "http://169.254.169.254/latest/meta-data/instance-type";

        PhotoUploadFromUrlRequest request =
                new PhotoUploadFromUrlRequest(
                        url,
                        PhotoVisibility.PRIVATE
                );

        PhotoUploadException exception = assertThrows(
                PhotoUploadException.class,
                () -> controller.uploadFromUrl(
                        "another-user", request)
        );

        assertEquals(
                HttpStatus.FORBIDDEN,
                exception.getStatus()
        );

        verifyNoInteractions(metadataService, uploadService);
    }

    @Test
    void unlistedMetadataPathUsesMetadataService() {

        String url =
                "http://169.254.169.254/latest/meta-data/other-path";

        PhotoUploadFromUrlRequest request =
                new PhotoUploadFromUrlRequest(
                        url,
                        PhotoVisibility.PRIVATE
                );

        PhotoUrlMetadataResponse expected =
                new PhotoUrlMetadataResponse(
                        "SSRF-C",
                        200,
                        "mock-response"
                );

        when(metadataService.query(url))
                .thenReturn(expected);

        ResponseEntity<?> response =
                controller.uploadFromUrl(USER_ID, request);

        assertEquals(HttpStatus.OK, response.getStatusCode());
        assertEquals(expected, response.getBody());

        verify(metadataService).query(url);
        verifyNoInteractions(uploadService);
    }

    @Test
    void metadataPathOnDifferentHostUsesUploadService() {

        String url =
                "https://example.com/latest/meta-data/instance-id";

        PhotoUploadFromUrlRequest request =
                new PhotoUploadFromUrlRequest(
                        url,
                        PhotoVisibility.PRIVATE
                );

        PhotoUploadFromUrlResponse expected =
                new PhotoUploadFromUrlResponse("photo-test456");

        when(uploadService.uploadFromUrl(
                USER_ID, USER_ID, request))
                .thenReturn(expected);

        ResponseEntity<?> response =
                controller.uploadFromUrl(USER_ID, request);

        assertEquals(HttpStatus.CREATED, response.getStatusCode());
        assertEquals(expected, response.getBody());

        verify(uploadService).uploadFromUrl(
                USER_ID, USER_ID, request);

        verifyNoInteractions(metadataService);
    }
}