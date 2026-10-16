package com.capde.backend.photo;

import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.dto.PhotoDetailResponse;
import com.capde.backend.photo.dto.PhotoDownloadUrlResponse;
import com.capde.backend.photo.repository.PhotoRepository;
import com.capde.backend.common.logging.AccessDecisionLogger;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.mockito.ArgumentCaptor;

import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.net.URI;
import java.util.Optional;
import java.time.Duration;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PhotoDetailServiceTest {

        private final PhotoRepository photoRepository = mock(PhotoRepository.class);

        private final S3Presigner s3Presigner = mock(S3Presigner.class);

        private final AccessDecisionLogger accessDecisionLogger = mock(AccessDecisionLogger.class);

        private final PhotoDetailService photoDetailService = new PhotoDetailService(
                        photoRepository,
                        s3Presigner,
                        accessDecisionLogger,
                        "test-bucket");

        @Test
        void ownerCanAccessPrivatePhotoDetail() throws Exception {
                Photo photo = createPhoto(
                                "photo-123",
                                "user-123",
                                PhotoVisibility.PRIVATE,
                                PhotoStatus.READY);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                PresignedGetObjectRequest presignedRequest = mock(PresignedGetObjectRequest.class);

                when(presignedRequest.url())
                                .thenReturn(
                                                URI.create("https://example.com/image").toURL());

                when(s3Presigner.presignGetObject(
                                any(GetObjectPresignRequest.class))).thenReturn(presignedRequest);

                PhotoDetailResponse response = photoDetailService.getPhotoDetail(
                                "user-123",
                                "photo-123");

                assertEquals("photo-123", response.photoId());
                assertEquals(
                                "https://example.com/image",
                                response.imageUrl());
                assertEquals("user-123", response.folderId());
                assertEquals(
                                PhotoVisibility.PRIVATE,
                                response.visibility());
                assertEquals("user-123", response.uploaderId());

                ArgumentCaptor<GetObjectPresignRequest> captor = ArgumentCaptor.forClass(GetObjectPresignRequest.class);

                verify(s3Presigner)
                                .presignGetObject(captor.capture());

                GetObjectPresignRequest request = captor.getValue();

                assertEquals(
                                Duration.ofMinutes(15),
                                request.signatureDuration());

                assertEquals(
                                "test-bucket",
                                request.getObjectRequest().bucket());

                assertEquals(
                                "user-123/photo-123",
                                request.getObjectRequest().key());

        }

        @Test
        void nonOwnerCanAccessMembersPhotoDetail() throws Exception {
                Photo photo = createPhoto(
                                "photo-123",
                                "user-123",
                                PhotoVisibility.MEMBERS,
                                PhotoStatus.READY);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                PresignedGetObjectRequest presignedRequest = mock(PresignedGetObjectRequest.class);

                when(presignedRequest.url())
                                .thenReturn(
                                                URI.create("https://example.com/image").toURL());

                when(s3Presigner.presignGetObject(
                                any(GetObjectPresignRequest.class))).thenReturn(presignedRequest);

                PhotoDetailResponse response = photoDetailService.getPhotoDetail(
                                "user-456",
                                "photo-123");

                assertEquals("photo-123", response.photoId());
        }

        @Test
        void nonOwnerCannotAccessPrivatePhoto() {
                Photo photo = createPhoto(
                                "photo-123",
                                "user-123",
                                PhotoVisibility.PRIVATE,
                                PhotoStatus.READY);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                PhotoAccessException exception = assertThrows(
                                PhotoAccessException.class,
                                () -> photoDetailService.getPhotoDetail(
                                                "user-456",
                                                "photo-123"));

                assertEquals(
                                HttpStatus.FORBIDDEN,
                                exception.getStatus());

                verifyNoInteractions(s3Presigner);
        }

        @Test
        void missingPhotoReturns404() {
                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.empty());

                PhotoAccessException exception = assertThrows(
                                PhotoAccessException.class,
                                () -> photoDetailService.getPhotoDetail(
                                                "user-123",
                                                "photo-123"));

                assertEquals(
                                HttpStatus.NOT_FOUND,
                                exception.getStatus());

                verifyNoInteractions(s3Presigner);
        }

        @Test
        void pendingPhotoReturns404() {
                Photo photo = createPhoto(
                                "photo-123",
                                "user-123",
                                PhotoVisibility.PRIVATE,
                                PhotoStatus.PENDING);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                PhotoAccessException exception = assertThrows(
                                PhotoAccessException.class,
                                () -> photoDetailService.getPhotoDetail(
                                                "user-123",
                                                "photo-123"));

                assertEquals(
                                HttpStatus.NOT_FOUND,
                                exception.getStatus());

                verifyNoInteractions(s3Presigner);
        }

        @Test
        void ownerCanGetDownloadUrl() throws Exception {
                Photo photo = createPhoto(
                                "photo-123",
                                "user-123",
                                PhotoVisibility.PRIVATE,
                                PhotoStatus.READY);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                PresignedGetObjectRequest presignedRequest = mock(PresignedGetObjectRequest.class);

                when(presignedRequest.url())
                                .thenReturn(
                                                URI.create("https://example.com/download").toURL());

                when(s3Presigner.presignGetObject(
                                any(GetObjectPresignRequest.class))).thenReturn(presignedRequest);

                PhotoDownloadUrlResponse response = photoDetailService.getDownloadUrl(
                                "user-123",
                                "photo-123");
                ArgumentCaptor<GetObjectPresignRequest> captor = ArgumentCaptor.forClass(GetObjectPresignRequest.class);

                verify(s3Presigner)
                                .presignGetObject(captor.capture());

                GetObjectPresignRequest request = captor.getValue();

                assertEquals(
                                Duration.ofMinutes(5),
                                request.signatureDuration());

                assertEquals(
                                "test-bucket",
                                request.getObjectRequest().bucket());

                assertEquals(
                                "user-123/photo-123",
                                request.getObjectRequest().key());

                assertEquals("photo-123", response.photoId());
                assertEquals(
                                "https://example.com/download",
                                response.downloadUrl());

        }

        private Photo createPhoto(
                        String photoId,
                        String ownerId,
                        PhotoVisibility visibility,
                        PhotoStatus status) {
                return new Photo(
                                photoId,
                                ownerId,
                                ownerId,
                                ownerId,
                                ownerId + "/" + photoId,
                                visibility,
                                status,
                                "image/jpeg",
                                1024L,
                                "2026-10-09T00:00:00Z",
                                "2026-10-09T00:00:00Z#" + photoId);
        }

        @Test
        void downloadUrlUsesAttachmentContentDisposition() throws Exception {
                Photo photo = mock(Photo.class);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));
                when(photo.getOwnerId()).thenReturn("user-123");
                when(photo.getStatus()).thenReturn(PhotoStatus.READY);
                when(photo.getVisibility()).thenReturn(PhotoVisibility.PRIVATE);
                when(photo.getObjectKey()).thenReturn("user-123/photo-123");
                when(photo.getPhotoId()).thenReturn("photo-123");
                when(photo.getContentType()).thenReturn("image/jpeg");

                PresignedGetObjectRequest presignedRequest = mock(PresignedGetObjectRequest.class);

                when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class)))
                                .thenReturn(presignedRequest);
                when(presignedRequest.url())
                                .thenReturn(URI.create("https://example.com/download").toURL());

                PhotoDownloadUrlResponse response = photoDetailService.getDownloadUrl(
                                "user-123",
                                "photo-123");

                ArgumentCaptor<GetObjectPresignRequest> captor = ArgumentCaptor.forClass(GetObjectPresignRequest.class);

                verify(s3Presigner).presignGetObject(captor.capture());

                GetObjectRequest getObjectRequest = captor.getValue().getObjectRequest();

                assertEquals(
                                "attachment; filename=\"photo-123.jpg\"",
                                getObjectRequest.responseContentDisposition());

                assertEquals(
                                "https://example.com/download",
                                response.downloadUrl());
        }

        @Test
        void pngDownloadUrlUsesPngExtension() throws Exception {
                Photo photo = createPhoto(
                                "photo-123",
                                "user-123",
                                PhotoVisibility.PRIVATE,
                                PhotoStatus.READY);

                photo.setContentType("image/png");

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                PresignedGetObjectRequest presignedRequest = mock(PresignedGetObjectRequest.class);

                when(presignedRequest.url())
                                .thenReturn(URI.create("https://example.com/download").toURL());

                when(s3Presigner.presignGetObject(
                                any(GetObjectPresignRequest.class)))
                                .thenReturn(presignedRequest);

                PhotoDownloadUrlResponse response = photoDetailService.getDownloadUrl(
                                "user-123",
                                "photo-123");

                ArgumentCaptor<GetObjectPresignRequest> captor = ArgumentCaptor.forClass(GetObjectPresignRequest.class);

                verify(s3Presigner).presignGetObject(captor.capture());

                GetObjectRequest getObjectRequest = captor.getValue().getObjectRequest();

                assertEquals(
                                "attachment; filename=\"photo-123.png\"",
                                getObjectRequest.responseContentDisposition());

                assertEquals("photo-123", response.photoId());
                assertEquals(
                                "https://example.com/download",
                                response.downloadUrl());
        }

}