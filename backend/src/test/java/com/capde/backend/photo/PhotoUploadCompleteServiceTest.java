package com.capde.backend.photo;

import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.repository.PhotoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PhotoUploadCompleteServiceTest {

        private PhotoRepository photoRepository;
        private S3Client s3Client;
        private PhotoUploadCompleteService service;

        @BeforeEach
        void setUp() {
                photoRepository = mock(PhotoRepository.class);
                s3Client = mock(S3Client.class);

                service = new PhotoUploadCompleteService(
                                photoRepository,
                                s3Client,
                                "test-bucket");
        }

        @Test
        void completeUploadChangesPendingPhotoToReady() {
                Photo photo = createPhoto(
                                "user-123",
                                PhotoStatus.PENDING);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                when(s3Client.headObject(any(HeadObjectRequest.class)))
                                .thenReturn(
                                                HeadObjectResponse.builder()
                                                                .contentType("image/jpeg")
                                                                .contentLength(1024L)
                                                                .build());

                service.completeUpload(
                                "user-123",
                                "photo-123");

                assertEquals(PhotoStatus.READY, photo.getStatus());
                assertEquals("image/jpeg", photo.getContentType());
                assertEquals(1024L, photo.getSize());

                verify(photoRepository).save(photo);

                ArgumentCaptor<HeadObjectRequest> captor = ArgumentCaptor.forClass(HeadObjectRequest.class);

                verify(s3Client).headObject(captor.capture());

                assertEquals(
                                "test-bucket",
                                captor.getValue().bucket());

                assertEquals(
                                "user-123/photo-123",
                                captor.getValue().key());
        }

        @Test
        void otherUserCannotCompleteUpload() {
                Photo photo = createPhoto(
                                "user-123",
                                PhotoStatus.PENDING);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                PhotoUploadCompleteException exception = assertThrows(
                                PhotoUploadCompleteException.class,
                                () -> service.completeUpload(
                                                "user-456",
                                                "photo-123"));

                assertEquals(
                                HttpStatus.FORBIDDEN,
                                exception.getStatus());

                verifyNoInteractions(s3Client);
                verify(photoRepository, never()).save(any());
        }

        @Test
        void missingPhotoReturns404() {
                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.empty());

                PhotoUploadCompleteException exception = assertThrows(
                                PhotoUploadCompleteException.class,
                                () -> service.completeUpload(
                                                "user-123",
                                                "photo-123"));

                assertEquals(
                                HttpStatus.NOT_FOUND,
                                exception.getStatus());

                verifyNoInteractions(s3Client);
        }

        @Test
        void alreadyReadyPhotoReturns409() {
                Photo photo = createPhoto(
                                "user-123",
                                PhotoStatus.READY);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                PhotoUploadCompleteException exception = assertThrows(
                                PhotoUploadCompleteException.class,
                                () -> service.completeUpload(
                                                "user-123",
                                                "photo-123"));

                assertEquals(
                                HttpStatus.CONFLICT,
                                exception.getStatus());

                verifyNoInteractions(s3Client);
                verify(photoRepository, never()).save(any());
        }

        @Test
        void missingS3ObjectReturnsUploadNotCompleted() {
                Photo photo = createPhoto(
                                "user-123",
                                PhotoStatus.PENDING);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                S3Exception s3Exception = mock(S3Exception.class);

                when(s3Exception.statusCode())
                                .thenReturn(404);

                when(s3Client.headObject(any(HeadObjectRequest.class)))
                                .thenThrow(s3Exception);

                PhotoUploadCompleteException exception = assertThrows(
                                PhotoUploadCompleteException.class,
                                () -> service.completeUpload(
                                                "user-123",
                                                "photo-123"));

                assertEquals(
                                HttpStatus.BAD_REQUEST,
                                exception.getStatus());

                assertEquals(
                                "UPLOAD_NOT_COMPLETED",
                                exception.getCode());

                verify(photoRepository)
                                .deleteById("photo-123");

                verify(photoRepository, never())
                                .save(any());
        }

        @Test
        void mismatchedContentTypeDeletesUpload() {
                Photo photo = createPhoto(
                                "user-123",
                                PhotoStatus.PENDING);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                when(s3Client.headObject(any(HeadObjectRequest.class)))
                                .thenReturn(
                                                HeadObjectResponse.builder()
                                                                .contentType("image/png")
                                                                .contentLength(1024L)
                                                                .build());

                PhotoUploadCompleteException exception = assertThrows(
                                PhotoUploadCompleteException.class,
                                () -> service.completeUpload(
                                                "user-123",
                                                "photo-123"));

                assertEquals(
                                HttpStatus.BAD_REQUEST,
                                exception.getStatus());

                assertEquals(
                                "UPLOAD_NOT_COMPLETED",
                                exception.getCode());

                verify(s3Client)
                                .deleteObject(any(DeleteObjectRequest.class));

                verify(photoRepository)
                                .deleteById("photo-123");

                verify(photoRepository, never())
                                .save(any());
        }

        @Test
        void emptyFileReturnsUploadNotCompleted() {
                Photo photo = createPhoto(
                                "user-123",
                                PhotoStatus.PENDING);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                when(s3Client.headObject(any(HeadObjectRequest.class)))
                                .thenReturn(
                                                HeadObjectResponse.builder()
                                                                .contentType("image/jpeg")
                                                                .contentLength(0L)
                                                                .build());

                PhotoUploadCompleteException exception = assertThrows(
                                PhotoUploadCompleteException.class,
                                () -> service.completeUpload(
                                                "user-123",
                                                "photo-123"));

                assertEquals(
                                HttpStatus.BAD_REQUEST,
                                exception.getStatus());

                assertEquals(
                                "UPLOAD_NOT_COMPLETED",
                                exception.getCode());

                verify(s3Client)
                                .deleteObject(any(DeleteObjectRequest.class));

                verify(photoRepository)
                                .deleteById("photo-123");
        }

        @Test
        void fileLargerThan10MbReturns413() {
                Photo photo = createPhoto(
                                "user-123",
                                PhotoStatus.PENDING);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                when(s3Client.headObject(any(HeadObjectRequest.class)))
                                .thenReturn(
                                                HeadObjectResponse.builder()
                                                                .contentType("image/jpeg")
                                                                .contentLength(
                                                                                10L * 1024 * 1024 + 1)
                                                                .build());

                PhotoUploadCompleteException exception = assertThrows(
                                PhotoUploadCompleteException.class,
                                () -> service.completeUpload(
                                                "user-123",
                                                "photo-123"));

                assertEquals(
                                HttpStatus.CONTENT_TOO_LARGE,
                                exception.getStatus());

                verify(s3Client)
                                .deleteObject(any(DeleteObjectRequest.class));

                verify(photoRepository)
                                .deleteById("photo-123");
        }

        @Test
        void exactly10MbIsAllowed() {
                Photo photo = createPhoto(
                                "user-123",
                                PhotoStatus.PENDING);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                when(s3Client.headObject(any(HeadObjectRequest.class)))
                                .thenReturn(
                                                HeadObjectResponse.builder()
                                                                .contentType("image/jpeg")
                                                                .contentLength(
                                                                                10L * 1024 * 1024)
                                                                .build());

                service.completeUpload(
                                "user-123",
                                "photo-123");

                assertEquals(
                                PhotoStatus.READY,
                                photo.getStatus());

                verify(photoRepository).save(photo);
        }

        private Photo createPhoto(
                        String ownerId,
                        PhotoStatus status) {
                return new Photo(
                                "photo-123",
                                ownerId,
                                ownerId,
                                ownerId,
                                ownerId + "/photo-123",
                                PhotoVisibility.PRIVATE,
                                status,
                                "image/jpeg",
                                1024L,
                                "2026-10-09T00:00:00Z",
                                "2026-10-09T00:00:00Z#photo-123");
        }

        @Test
        void pngUploadChangesPendingPhotoToReady() {
                Photo photo = createPhoto(
                                "user-123",
                                PhotoStatus.PENDING);

                // 업로드 준비 단계에서 PNG로 등록한 사진
                photo.setContentType("image/png");

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                when(s3Client.headObject(any(HeadObjectRequest.class)))
                                .thenReturn(
                                                HeadObjectResponse.builder()
                                                                .contentType("image/png")
                                                                .contentLength(1024L)
                                                                .build());

                service.completeUpload("user-123", "photo-123");

                assertEquals(PhotoStatus.READY, photo.getStatus());
                assertEquals("image/png", photo.getContentType());
                assertEquals(1024L, photo.getSize());

                verify(photoRepository).save(photo);
                verify(s3Client, never())
                                .deleteObject(any(DeleteObjectRequest.class));
        }

        @Test
        void unsupportedContentTypeDeletesUpload() {
                Photo photo = createPhoto(
                                "user-123",
                                PhotoStatus.PENDING);

                when(photoRepository.findById("photo-123"))
                                .thenReturn(Optional.of(photo));

                when(s3Client.headObject(any(HeadObjectRequest.class)))
                                .thenReturn(
                                                HeadObjectResponse.builder()
                                                                .contentType("image/gif")
                                                                .contentLength(1024L)
                                                                .build());

                PhotoUploadCompleteException exception = assertThrows(
                                PhotoUploadCompleteException.class,
                                () -> service.completeUpload(
                                                "user-123", "photo-123"));

                assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());
                assertEquals("UPLOAD_NOT_COMPLETED", exception.getCode());

                verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
                verify(photoRepository).deleteById("photo-123");
                verify(photoRepository, never()).save(any());
        }
}