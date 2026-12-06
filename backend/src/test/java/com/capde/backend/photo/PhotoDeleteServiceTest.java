package com.capde.backend.photo;

import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.repository.PhotoRepository;
import com.capde.backend.common.logging.AccessDecisionLogger;
import com.capde.backend.photo.domain.PhotoVisibility;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PhotoDeleteServiceTest {

        private PhotoRepository photoRepository;
        private S3Client s3Client;
        private AccessDecisionLogger accessDecisionLogger;
        private PhotoDeleteService photoDeleteService;

        @BeforeEach
        void setUp() {
                photoRepository = mock(PhotoRepository.class);
                s3Client = mock(S3Client.class);
                accessDecisionLogger = mock(AccessDecisionLogger.class);

                photoDeleteService = new PhotoDeleteService(
                                photoRepository,
                                s3Client,
                                accessDecisionLogger,
                                "test-bucket");
        }

        @Test
        void ownerCanDeletePhoto() {
                Photo photo = mock(Photo.class);

                when(photoRepository.findById("photo-1"))
                                .thenReturn(Optional.of(photo));
                when(photo.getOwnerId()).thenReturn("user-1");
                when(photo.getObjectKey()).thenReturn("user-1/photo-1");
                when(photo.getVisibility()).thenReturn(PhotoVisibility.PRIVATE);

                photoDeleteService.deletePhoto(
                                "user-1",
                                "photo-1");

                verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
                verify(photoRepository).deleteById("photo-1");
                verify(accessDecisionLogger).log(
                                "user-1", "photo-1", "user-1", "PRIVATE",
                                "ALLOW", "OWNER_DELETED");
        }

        @Test
        void nonOwnerCannotDeletePhoto() {
                Photo photo = mock(Photo.class);

                when(photoRepository.findById("photo-1"))
                                .thenReturn(Optional.of(photo));
                when(photo.getOwnerId()).thenReturn("owner");

                when(photo.getVisibility()).thenReturn(PhotoVisibility.MEMBERS);

                assertThrows(
                                PhotoAccessException.class,
                                () -> photoDeleteService.deletePhoto(
                                                "other-user",
                                                "photo-1"));

                verifyNoInteractions(s3Client);
                verify(photoRepository, never()).deleteById(any());
                verify(accessDecisionLogger).log(
                                "other-user", "photo-1", "owner", "MEMBERS",
                                "DENY", "NOT_OWNER");
        }

        @Test
        void missingPhotoReturnsError() {
                when(photoRepository.findById("photo-1"))
                                .thenReturn(Optional.empty());

                assertThrows(
                                PhotoAccessException.class,
                                () -> photoDeleteService.deletePhoto(
                                                "user-1",
                                                "photo-1"));

                verifyNoInteractions(s3Client);
                verify(photoRepository, never()).deleteById(any());
                verify(accessDecisionLogger).log(
                                "user-1", "photo-1", null, null,
                                "DENY", "PHOTO_NOT_FOUND");
        }

        @Test
        void s3FailureDoesNotDeleteDatabaseRecord() {
                Photo photo = mock(Photo.class);

                when(photoRepository.findById("photo-1"))
                                .thenReturn(Optional.of(photo));
                when(photo.getOwnerId()).thenReturn("user-1");
                when(photo.getObjectKey()).thenReturn("user-1/photo-1");

                doThrow(RuntimeException.class)
                                .when(s3Client)
                                .deleteObject(any(DeleteObjectRequest.class));

                assertThrows(
                                RuntimeException.class,
                                () -> photoDeleteService.deletePhoto(
                                                "user-1",
                                                "photo-1"));

                verify(photoRepository, never()).deleteById(any());
                verifyNoInteractions(accessDecisionLogger);
        }

        @Test
        void databaseFailureOccursAfterS3Deletion() {
                Photo photo = mock(Photo.class);

                when(photoRepository.findById("photo-1"))
                                .thenReturn(Optional.of(photo));
                when(photo.getOwnerId()).thenReturn("user-1");
                when(photo.getObjectKey()).thenReturn("user-1/photo-1");

                doThrow(RuntimeException.class)
                                .when(photoRepository)
                                .deleteById("photo-1");

                assertThrows(
                                RuntimeException.class,
                                () -> photoDeleteService.deletePhoto(
                                                "user-1",
                                                "photo-1"));

                verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
                verify(photoRepository).deleteById("photo-1");
                verifyNoInteractions(accessDecisionLogger);
        }
}