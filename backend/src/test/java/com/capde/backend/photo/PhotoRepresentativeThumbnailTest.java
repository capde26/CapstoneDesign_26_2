
package com.capde.backend.photo;

import com.capde.backend.common.logging.AccessDecisionLogger;
import com.capde.backend.folder.FolderRepository;
import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.repository.PhotoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.net.URI;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PhotoRepresentativeThumbnailTest {

    private PhotoRepository photoRepository;
    private S3Presigner s3Presigner;
    private PhotoListService service;

    @BeforeEach
    void setUp() {
        photoRepository = mock(PhotoRepository.class);
        s3Presigner = mock(S3Presigner.class);

        service = new PhotoListService(
                photoRepository,
                mock(FolderRepository.class),
                s3Presigner,
                mock(S3Client.class),
                mock(AccessDecisionLogger.class),
                "test-bucket");
    }

    @Test
    void selectsOldestReadyMembersPhoto() throws Exception {
        Photo newer = createPhoto(
                "newer", PhotoStatus.READY,
                PhotoVisibility.MEMBERS, "2026-10-03T00:00:00Z");

        Photo oldest = createPhoto(
                "oldest", PhotoStatus.READY,
                PhotoVisibility.MEMBERS, "2026-10-01T00:00:00Z");

        Photo privatePhoto = createPhoto(
                "private", PhotoStatus.READY,
                PhotoVisibility.PRIVATE, "2026-09-29T00:00:00Z");

        Photo pending = createPhoto(
                "pending", PhotoStatus.PENDING,
                PhotoVisibility.MEMBERS, "2026-09-28T00:00:00Z");

        when(photoRepository.findPhotoIdsByFolderId("user-123"))
                .thenReturn(List.of(
                        "newer", "private", "pending", "oldest"));

        when(photoRepository.findById("newer"))
                .thenReturn(Optional.of(newer));
        when(photoRepository.findById("oldest"))
                .thenReturn(Optional.of(oldest));
        when(photoRepository.findById("private"))
                .thenReturn(Optional.of(privatePhoto));
        when(photoRepository.findById("pending"))
                .thenReturn(Optional.of(pending));

        PresignedGetObjectRequest presigned =
                mock(PresignedGetObjectRequest.class);

        when(presigned.url())
                .thenReturn(URI.create("https://example.com/oldest").toURL());

        when(s3Presigner.presignGetObject(
                any(GetObjectPresignRequest.class)))
                .thenReturn(presigned);

        String url = service.getRepresentativeThumbnailUrl("user-123");

        assertEquals("https://example.com/oldest", url);

        var captor = org.mockito.ArgumentCaptor.forClass(
                GetObjectPresignRequest.class);

        verify(s3Presigner).presignGetObject(captor.capture());

        assertEquals(
                "user-123/oldest",
                captor.getValue().getObjectRequest().key());
    }

    @Test
    void noMembersPhotoReturnsNull() {
        Photo privatePhoto = createPhoto(
                "private", PhotoStatus.READY,
                PhotoVisibility.PRIVATE, "2026-10-01T00:00:00Z");

        when(photoRepository.findPhotoIdsByFolderId("user-123"))
                .thenReturn(List.of("private"));

        when(photoRepository.findById("private"))
                .thenReturn(Optional.of(privatePhoto));

        String url = service.getRepresentativeThumbnailUrl("user-123");

        assertNull(url);
        verifyNoInteractions(s3Presigner);
    }

    private Photo createPhoto(
            String photoId,
            PhotoStatus status,
            PhotoVisibility visibility,
            String createdAt) {

        return new Photo(
                photoId,
                "user-123",
                "user-123",
                "user-123",
                "user-123/" + photoId,
                visibility,
                status,
                "image/jpeg",
                1024L,
                createdAt,
                createdAt + "#" + photoId);
    }
}
