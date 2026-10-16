package com.capde.backend.photo;

import com.capde.backend.folder.Folder;
import com.capde.backend.folder.FolderRepository;
import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.dto.PhotoListItemResponse;
import com.capde.backend.photo.repository.PhotoRepository;
import com.capde.backend.common.logging.AccessDecisionLogger;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

import java.net.URI;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PhotoListServiceTest {

        private final PhotoRepository photoRepository = mock(PhotoRepository.class);

        private final FolderRepository folderRepository = mock(FolderRepository.class);

        private final S3Presigner s3Presigner = mock(S3Presigner.class);

        private final S3Client s3Client = mock(S3Client.class);

        private final AccessDecisionLogger accessDecisionLogger = mock(AccessDecisionLogger.class);

        private final PhotoListService photoListService = new PhotoListService(
                        photoRepository,
                        folderRepository,
                        s3Presigner,
                        s3Client,
                        accessDecisionLogger,
                        "test-bucket");

        @Test
        void ownerCanSeePrivateAndMembersPhotos() throws Exception {
                Folder folder = new Folder(
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123",
                                "2026-10-09T00:00:00Z");

                Photo privatePhoto = createPhoto(
                                "photo-private",
                                PhotoVisibility.PRIVATE);

                Photo membersPhoto = createPhoto(
                                "photo-members",
                                PhotoVisibility.MEMBERS);

                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.of(folder));

                when(photoRepository.findPhotoIdsByFolderId("user-123"))
                                .thenReturn(List.of(
                                                "photo-private",
                                                "photo-members"));

                when(photoRepository.findById("photo-private"))
                                .thenReturn(Optional.of(privatePhoto));

                when(photoRepository.findById("photo-members"))
                                .thenReturn(Optional.of(membersPhoto));

                PresignedGetObjectRequest presignedRequest = mock(PresignedGetObjectRequest.class);

                when(presignedRequest.url())
                                .thenReturn(
                                                URI.create("https://example.com/image").toURL());

                when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class)))
                                .thenReturn(presignedRequest);
                List<PhotoListItemResponse> result = photoListService.getFolderPhotos(
                                "user-123",
                                "user-123");

                assertEquals(2, result.size());
                assertEquals(
                                "photo-private",
                                result.get(0).photoId());
                assertEquals(
                                "photo-members",
                                result.get(1).photoId());

                var presignCaptor = org.mockito.ArgumentCaptor.forClass(GetObjectPresignRequest.class);

                verify(s3Presigner, times(2))
                                .presignGetObject(presignCaptor.capture());

                List<GetObjectPresignRequest> capturedRequests = presignCaptor.getAllValues();

                for (GetObjectPresignRequest capturedRequest : capturedRequests) {
                        assertEquals(
                                        java.time.Duration.ofMinutes(15),
                                        capturedRequest.signatureDuration());

                        assertEquals(
                                        "test-bucket",
                                        capturedRequest.getObjectRequest().bucket());
                }

                assertEquals(
                                "user-123/photo-private",
                                capturedRequests.get(0).getObjectRequest().key());

                assertEquals(
                                "user-123/photo-members",
                                capturedRequests.get(1).getObjectRequest().key());

                verify(accessDecisionLogger).log(
                                "user-123", "photo-private", "user-123", "PRIVATE",
                                "ALLOW", "OWNER_ACCESS");

                verify(accessDecisionLogger).log(
                                "user-123", "photo-members", "user-123", "MEMBERS",
                                "ALLOW", "OWNER_ACCESS");

        }

        @Test
        void nonOwnerCanSeeOnlyMembersPhotos() throws Exception {
                Folder folder = new Folder(
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123",
                                "2026-10-09T00:00:00Z");

                Photo privatePhoto = createPhoto(
                                "photo-private",
                                PhotoVisibility.PRIVATE);

                Photo membersPhoto = createPhoto(
                                "photo-members",
                                PhotoVisibility.MEMBERS);

                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.of(folder));

                when(photoRepository.findPhotoIdsByFolderId("user-123"))
                                .thenReturn(List.of(
                                                "photo-private",
                                                "photo-members"));

                when(photoRepository.findById("photo-private"))
                                .thenReturn(Optional.of(privatePhoto));

                when(photoRepository.findById("photo-members"))
                                .thenReturn(Optional.of(membersPhoto));

                PresignedGetObjectRequest presignedRequest = mock(PresignedGetObjectRequest.class);

                when(presignedRequest.url())
                                .thenReturn(
                                                URI.create("https://example.com/image").toURL());

                when(s3Presigner.presignGetObject(any(GetObjectPresignRequest.class)))
                                .thenReturn(presignedRequest);

                List<PhotoListItemResponse> result = photoListService.getFolderPhotos(
                                "user-456",
                                "user-123");

                assertEquals(1, result.size());
                assertEquals(
                                "photo-members",
                                result.get(0).photoId());
                assertEquals(
                                PhotoVisibility.MEMBERS,
                                result.get(0).visibility());

                verify(accessDecisionLogger).log(
                                "user-456", "photo-private", "user-123", "PRIVATE",
                                "DENY", "PRIVATE_NON_OWNER");

                verify(accessDecisionLogger).log(
                                "user-456", "photo-members", "user-123", "MEMBERS",
                                "ALLOW", "MEMBERS_ACCESS");
        }

        private Photo createPhoto(
                        String photoId,
                        PhotoVisibility visibility) {
                return new Photo(
                                photoId,
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123/" + photoId,
                                visibility,
                                PhotoStatus.READY,
                                "image/jpeg",
                                1024L,
                                "2026-10-09T00:00:00Z",
                                "2026-10-09T00:00:00Z#" + photoId);
        }

        @Test
        void pendingPhotoIsNotReturned() throws Exception {
                Folder folder = new Folder(
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123",
                                "2026-10-09T00:00:00Z");

                Photo pendingPhoto = new Photo(
                                "photo-pending",
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123/photo-pending",
                                PhotoVisibility.PRIVATE,
                                PhotoStatus.PENDING,
                                "image/jpeg",
                                1024L,
                                "2026-10-09T00:00:00Z",
                                "2026-10-09T00:00:00Z#photo-pending");

                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.of(folder));

                when(photoRepository.findPhotoIdsByFolderId("user-123"))
                                .thenReturn(List.of("photo-pending"));

                when(photoRepository.findById("photo-pending"))
                                .thenReturn(Optional.of(pendingPhoto));

                List<PhotoListItemResponse> result = photoListService.getFolderPhotos(
                                "user-123",
                                "user-123");

                assertTrue(result.isEmpty());

                verifyNoInteractions(s3Presigner);

                verify(accessDecisionLogger).log(
                                "user-123", "photo-pending", "user-123", "PRIVATE",
                                "DENY", "PHOTO_NOT_READY");
        }

        @Test
        void missingFolderReturns404() {
                when(folderRepository.findById("missing-folder"))
                                .thenReturn(Optional.empty());

                PhotoListException exception = assertThrows(
                                PhotoListException.class,
                                () -> photoListService.getFolderPhotos(
                                                "user-123",
                                                "missing-folder"));

                assertEquals(
                                HttpStatus.NOT_FOUND,
                                exception.getStatus());

                assertEquals(
                                "폴더를 찾을 수 없습니다.",
                                exception.getMessage());

                verifyNoInteractions(photoRepository);
                verifyNoInteractions(s3Presigner);
                verify(accessDecisionLogger).log(
                                "user-123", null, null, null,
                                "DENY", "FOLDER_NOT_FOUND");
        }

        @Test
        void expiredPendingPhotoIsDeleted() {
                Folder folder = new Folder(
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123",
                                "2026-10-09T00:00:00Z");

                Photo expiredPendingPhoto = new Photo(
                                "photo-pending",
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123/photo-pending",
                                PhotoVisibility.PRIVATE,
                                PhotoStatus.PENDING,
                                "image/jpeg",
                                1024L,
                                "2020-01-01T00:00:00Z",
                                "2020-01-01T00:00:00Z#photo-pending");

                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.of(folder));

                when(photoRepository.findPhotoIdsByFolderId("user-123"))
                                .thenReturn(List.of("photo-pending"));

                when(photoRepository.findById("photo-pending"))
                                .thenReturn(Optional.of(expiredPendingPhoto));

                List<PhotoListItemResponse> result = photoListService.getFolderPhotos(
                                "user-123",
                                "user-123");

                assertTrue(result.isEmpty());

                var deleteCaptor = org.mockito.ArgumentCaptor.forClass(DeleteObjectRequest.class);

                verify(s3Client).deleteObject(deleteCaptor.capture());

                DeleteObjectRequest deleteRequest = deleteCaptor.getValue();

                assertEquals(
                                "test-bucket",
                                deleteRequest.bucket());

                assertEquals(
                                "user-123/photo-pending",
                                deleteRequest.key());

                verify(photoRepository)
                                .deleteById("photo-pending");

                verifyNoInteractions(s3Presigner);
                verify(accessDecisionLogger).log(
                                "user-123", "photo-pending", "user-123", "PRIVATE",
                                "DENY", "PHOTO_NOT_READY");
        }

        @Test
        void recentPendingPhotoIsNotDeleted() {
                Folder folder = new Folder(
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123",
                                "2026-10-09T00:00:00Z");

                String recentCreatedAt = java.time.Instant.now()
                                .minus(java.time.Duration.ofMinutes(5))
                                .toString();

                Photo recentPendingPhoto = new Photo(
                                "photo-pending",
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123/photo-pending",
                                PhotoVisibility.PRIVATE,
                                PhotoStatus.PENDING,
                                "image/jpeg",
                                1024L,
                                recentCreatedAt,
                                recentCreatedAt + "#photo-pending");

                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.of(folder));

                when(photoRepository.findPhotoIdsByFolderId("user-123"))
                                .thenReturn(List.of("photo-pending"));

                when(photoRepository.findById("photo-pending"))
                                .thenReturn(Optional.of(recentPendingPhoto));

                List<PhotoListItemResponse> result = photoListService.getFolderPhotos(
                                "user-123",
                                "user-123");

                assertTrue(result.isEmpty());

                verify(s3Client, never())
                                .deleteObject(any(DeleteObjectRequest.class));

                verify(photoRepository, never())
                                .deleteById(anyString());

                verifyNoInteractions(s3Presigner);
                verify(accessDecisionLogger).log(
                                "user-123", "photo-pending", "user-123", "PRIVATE",
                                "DENY", "PHOTO_NOT_READY");
        }

}