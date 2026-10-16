package com.capde.backend.photo;

import com.capde.backend.folder.Folder;
import com.capde.backend.folder.FolderService;
import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.dto.PhotoUploadPrepareRequest;
import com.capde.backend.photo.dto.PhotoUploadPrepareResponse;
import com.capde.backend.photo.repository.PhotoRepository;
import com.capde.backend.auth.CognitoUserService;
import com.capde.backend.auth.CurrentUserProvider;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.net.URI;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PhotoUploadServiceTest {

        private final PhotoRepository photoRepository = mock(PhotoRepository.class);

        private final FolderService folderService = mock(FolderService.class);

        private final S3Presigner s3Presigner = mock(S3Presigner.class);

        private final CognitoUserService cognitoUserService = mock(CognitoUserService.class);

        private final CurrentUserProvider currentUserProvider = mock(CurrentUserProvider.class);

        private final PhotoUploadService photoUploadService = new PhotoUploadService(
                        photoRepository,
                        folderService,
                        s3Presigner,
                        cognitoUserService,
                        currentUserProvider,
                        "test-bucket");

        // 아래부터 기존 @Test 메서드들 유지
        @Test
        void prepareUploadSucceeds() throws Exception {
                String userId = "user-123";

                Folder folder = new Folder(
                                userId,
                                userId,
                                userId,
                                userId,
                                "2026-10-09T00:00:00Z");

                when(currentUserProvider.getCurrentAccessToken())
                                .thenReturn("test-access-token");

                when(cognitoUserService.getUserName(
                                "test-access-token", userId))
                                .thenReturn("홍길동");

                when(folderService.getOrCreateFolder(userId, "홍길동"))
                                .thenReturn(folder);

                PresignedPutObjectRequest presignedRequest = mock(PresignedPutObjectRequest.class);

                when(presignedRequest.url())
                                .thenReturn(
                                                URI.create("https://example.com/upload").toURL());

                when(s3Presigner.presignPutObject(any(PutObjectPresignRequest.class)))
                                .thenReturn(presignedRequest);

                PhotoUploadPrepareRequest request = new PhotoUploadPrepareRequest(
                                PhotoVisibility.PRIVATE,
                                "image/jpeg",
                                1024);

                PhotoUploadPrepareResponse response = photoUploadService.prepareUpload(
                                userId,
                                userId,
                                request);

                assertNotNull(response.photoId());
                assertEquals(
                                "https://example.com/upload",
                                response.uploadUrl());

                var photoCaptor = org.mockito.ArgumentCaptor.forClass(Photo.class);

                verify(photoRepository).save(photoCaptor.capture());

                Photo savedPhoto = photoCaptor.getValue();

                assertEquals("user-123", savedPhoto.getOwnerId());
                assertEquals("user-123", savedPhoto.getUploaderId());
                assertEquals("user-123", savedPhoto.getFolderId());
                assertEquals(PhotoStatus.PENDING, savedPhoto.getStatus());
                assertEquals(PhotoVisibility.PRIVATE, savedPhoto.getVisibility());
                assertEquals("image/jpeg", savedPhoto.getContentType());
                assertEquals(1024L, savedPhoto.getSize());

                assertNotNull(savedPhoto.getPhotoId());
                assertTrue(savedPhoto.getObjectKey().startsWith("user-123/"));
                assertTrue(savedPhoto.getObjectKey().endsWith(savedPhoto.getPhotoId()));
                assertTrue(savedPhoto.getCreatedAtPhotoId().endsWith("#" + savedPhoto.getPhotoId()));

                var presignCaptor = org.mockito.ArgumentCaptor.forClass(PutObjectPresignRequest.class);

                verify(s3Presigner).presignPutObject(presignCaptor.capture());

                PutObjectPresignRequest capturedPresignRequest = presignCaptor.getValue();

                assertEquals(
                                java.time.Duration.ofMinutes(10),
                                capturedPresignRequest.signatureDuration());

                assertEquals(
                                "test-bucket",
                                capturedPresignRequest.putObjectRequest().bucket());

                assertEquals(
                                savedPhoto.getObjectKey(),
                                capturedPresignRequest.putObjectRequest().key());
                verify(s3Presigner).presignPutObject(any(PutObjectPresignRequest.class));
                verify(cognitoUserService).getUserName(
                                "test-access-token", "user-123");

                verify(folderService).getOrCreateFolder(
                                "user-123", "홍길동");
        }

        @Test
        void uploadToAnotherUsersFolderFails() {
                PhotoUploadPrepareRequest request = new PhotoUploadPrepareRequest(
                                PhotoVisibility.PRIVATE,
                                "image/jpeg",
                                1024);

                PhotoUploadException exception = assertThrows(
                                PhotoUploadException.class,
                                () -> photoUploadService.prepareUpload(
                                                "user-123",
                                                "user-456",
                                                request));

                assertEquals(HttpStatus.FORBIDDEN, exception.getStatus());

                verifyNoInteractions(photoRepository);
                verifyNoInteractions(folderService);
                verifyNoInteractions(s3Presigner);
        }

        @Test
        void invalidFileTypeFails() {
                PhotoUploadPrepareRequest request = new PhotoUploadPrepareRequest(
                                PhotoVisibility.PRIVATE,
                                "image/gif",
                                1024);

                PhotoUploadException exception = assertThrows(
                                PhotoUploadException.class,
                                () -> photoUploadService.prepareUpload(
                                                "user-123",
                                                "user-123",
                                                request));

                assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
                assertEquals(
                                "INVALID_FILE_TYPE",
                                exception.getCode());
                assertEquals(
                                "JPG, JPEG 또는 PNG 파일만 업로드할 수 있습니다.",
                                exception.getMessage());
        }

        @Test
        void fileLargerThan10MbFails() {
                PhotoUploadPrepareRequest request = new PhotoUploadPrepareRequest(
                                PhotoVisibility.PRIVATE,
                                "image/jpeg",
                                10 * 1024 * 1024 + 1);

                PhotoUploadException exception = assertThrows(
                                PhotoUploadException.class,
                                () -> photoUploadService.prepareUpload(
                                                "user-123",
                                                "user-123",
                                                request));

                assertEquals(
                                HttpStatus.CONTENT_TOO_LARGE,
                                exception.getStatus());
        }

        @Test
        void missingVisibilityFails() {
                PhotoUploadPrepareRequest request = new PhotoUploadPrepareRequest(
                                null,
                                "image/jpeg",
                                1024);

                PhotoUploadException exception = assertThrows(
                                PhotoUploadException.class,
                                () -> photoUploadService.prepareUpload(
                                                "user-123",
                                                "user-123",
                                                request));

                assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
                assertEquals("공개 범위가 필요합니다.", exception.getMessage());

                verifyNoInteractions(photoRepository);
                verifyNoInteractions(folderService);
                verifyNoInteractions(s3Presigner);
        }

        @Test
        void invalidFileSizeFails() {
                PhotoUploadPrepareRequest request = new PhotoUploadPrepareRequest(
                                PhotoVisibility.PRIVATE,
                                "image/jpeg",
                                0);

                PhotoUploadException exception = assertThrows(
                                PhotoUploadException.class,
                                () -> photoUploadService.prepareUpload(
                                                "user-123",
                                                "user-123",
                                                request));

                assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
                assertEquals("파일 크기가 올바르지 않습니다.", exception.getMessage());

                verifyNoInteractions(photoRepository);
                verifyNoInteractions(folderService);
                verifyNoInteractions(s3Presigner);
        }

        @Test
        void exactly10MbSucceeds() throws Exception {
                String userId = "user-123";

                Folder folder = new Folder(
                                userId,
                                userId,
                                userId,
                                userId,
                                "2026-10-09T00:00:00Z");

                when(currentUserProvider.getCurrentAccessToken())
                                .thenReturn("test-access-token");

                when(cognitoUserService.getUserName(
                                "test-access-token", userId))
                                .thenReturn("홍길동");

                when(folderService.getOrCreateFolder(userId, "홍길동"))
                                .thenReturn(folder);

                PresignedPutObjectRequest presignedRequest = mock(PresignedPutObjectRequest.class);

                when(presignedRequest.url())
                                .thenReturn(
                                                URI.create("https://example.com/upload").toURL());

                when(s3Presigner.presignPutObject(any(PutObjectPresignRequest.class)))
                                .thenReturn(presignedRequest);

                PhotoUploadPrepareRequest request = new PhotoUploadPrepareRequest(
                                PhotoVisibility.PRIVATE,
                                "image/jpeg",
                                10L * 1024 * 1024);

                PhotoUploadPrepareResponse response = photoUploadService.prepareUpload(
                                userId,
                                userId,
                                request);

                assertNotNull(response.photoId());
                assertEquals(
                                "https://example.com/upload",
                                response.uploadUrl());

                verify(photoRepository).save(any(Photo.class));
                verify(folderService).getOrCreateFolder(userId, "홍길동");
                verify(s3Presigner).presignPutObject(any(PutObjectPresignRequest.class));
        }

        @Test
        void pngUploadPrepareSucceeds() throws Exception {
                String userId = "user-123";

                Folder folder = new Folder(
                                userId,
                                userId,
                                "홍길동",
                                "홍길동",
                                "2026-10-09T00:00:00Z");

                when(currentUserProvider.getCurrentAccessToken())
                                .thenReturn("test-access-token");

                when(cognitoUserService.getUserName(
                                "test-access-token", userId))
                                .thenReturn("홍길동");

                when(folderService.getOrCreateFolder(userId, "홍길동"))
                                .thenReturn(folder);

                PresignedPutObjectRequest presignedRequest = mock(PresignedPutObjectRequest.class);

                when(presignedRequest.url())
                                .thenReturn(
                                                URI.create("https://example.com/upload").toURL());

                when(s3Presigner.presignPutObject(
                                any(PutObjectPresignRequest.class)))
                                .thenReturn(presignedRequest);

                PhotoUploadPrepareRequest request = new PhotoUploadPrepareRequest(
                                PhotoVisibility.MEMBERS,
                                "image/png",
                                1024L);

                PhotoUploadPrepareResponse response = photoUploadService.prepareUpload(
                                userId,
                                userId,
                                request);

                assertNotNull(response.photoId());
                assertEquals(
                                "https://example.com/upload",
                                response.uploadUrl());

                var photoCaptor = org.mockito.ArgumentCaptor.forClass(Photo.class);

                verify(photoRepository).save(photoCaptor.capture());

                Photo savedPhoto = photoCaptor.getValue();

                assertEquals("image/png", savedPhoto.getContentType());
                assertEquals(PhotoVisibility.MEMBERS, savedPhoto.getVisibility());
                assertEquals(PhotoStatus.PENDING, savedPhoto.getStatus());

                verify(folderService).getOrCreateFolder(
                                userId, "홍길동");

                verify(s3Presigner).presignPutObject(
                                any(PutObjectPresignRequest.class));
        }

}
