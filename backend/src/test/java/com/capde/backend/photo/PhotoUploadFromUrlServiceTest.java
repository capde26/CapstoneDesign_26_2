
package com.capde.backend.photo;

import com.capde.backend.auth.CognitoUserService;
import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.folder.Folder;
import com.capde.backend.folder.FolderService;
import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.dto.PhotoUploadFromUrlRequest;
import com.capde.backend.photo.dto.PhotoUploadFromUrlResponse;
import com.capde.backend.photo.repository.PhotoRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class PhotoUploadFromUrlServiceTest {

    private RemoteImageDownloader downloader;
    private PhotoRepository photoRepository;
    private FolderService folderService;
    private CognitoUserService cognitoUserService;
    private CurrentUserProvider currentUserProvider;
    private S3Client s3Client;
    private PhotoUploadFromUrlService service;

    private static final String USER_ID = "user-123";
    private static final String IMAGE_URL =
            "https://example.com/image.png";

    @BeforeEach
    void setUp() {
        downloader = mock(RemoteImageDownloader.class);
        photoRepository = mock(PhotoRepository.class);
        folderService = mock(FolderService.class);
        cognitoUserService = mock(CognitoUserService.class);
        currentUserProvider = mock(CurrentUserProvider.class);
        s3Client = mock(S3Client.class);

        service = new PhotoUploadFromUrlService(
                downloader,
                photoRepository,
                folderService,
                cognitoUserService,
                currentUserProvider,
                s3Client,
                "test-bucket");
    }

    @Test
    void successfulUploadSavesPhotoToS3AndDynamoDB() {
        byte[] imageBytes = {
                (byte) 0x89, 0x50, 0x4E, 0x47,
                0x0D, 0x0A, 0x1A, 0x0A
        };

        when(downloader.download(IMAGE_URL))
                .thenReturn(
                        new RemoteImageDownloader.DownloadedImage(
                                imageBytes, "image/png"));

        when(currentUserProvider.getCurrentAccessToken())
                .thenReturn("test-access-token");

        when(cognitoUserService.getUserName(
                "test-access-token", USER_ID))
                .thenReturn("홍길동");

        Folder folder = new Folder(
                USER_ID,
                USER_ID,
                "홍길동",
                "홍길동",
                "2026-10-16T00:00:00Z");

        when(folderService.getOrCreateFolder(USER_ID, "홍길동"))
                .thenReturn(folder);

        PhotoUploadFromUrlRequest request =
                new PhotoUploadFromUrlRequest(
                        IMAGE_URL,
                        PhotoVisibility.MEMBERS);

        PhotoUploadFromUrlResponse response =
                service.uploadFromUrl(USER_ID, USER_ID, request);

        assertNotNull(response.photoId());
        assertFalse(response.photoId().isBlank());

        // S3 저장 확인
        ArgumentCaptor<PutObjectRequest> s3Captor =
                ArgumentCaptor.forClass(PutObjectRequest.class);

        verify(s3Client).putObject(
                s3Captor.capture(),
                any(RequestBody.class));

        assertEquals("test-bucket", s3Captor.getValue().bucket());
        assertEquals("image/png", s3Captor.getValue().contentType());
        assertEquals(
                USER_ID + "/" + response.photoId(),
                s3Captor.getValue().key());

        // DynamoDB 사진 정보 확인
        ArgumentCaptor<Photo> photoCaptor =
                ArgumentCaptor.forClass(Photo.class);

        verify(photoRepository).save(photoCaptor.capture());

        Photo savedPhoto = photoCaptor.getValue();

        assertEquals(response.photoId(), savedPhoto.getPhotoId());
        assertEquals(USER_ID, savedPhoto.getOwnerId());
        assertEquals(USER_ID, savedPhoto.getFolderId());
        assertEquals(PhotoStatus.READY, savedPhoto.getStatus());
        assertEquals(PhotoVisibility.MEMBERS, savedPhoto.getVisibility());
        assertEquals("image/png", savedPhoto.getContentType());
        assertEquals(imageBytes.length, savedPhoto.getSize());
    }

    @Test
    void cannotUploadToOtherUsersFolder() {
        PhotoUploadFromUrlRequest request =
                new PhotoUploadFromUrlRequest(
                        IMAGE_URL,
                        PhotoVisibility.MEMBERS);

        PhotoUploadException exception = assertThrows(
                PhotoUploadException.class,
                () -> service.uploadFromUrl(
                        USER_ID, "user-456", request));

        assertEquals(HttpStatus.FORBIDDEN, exception.getStatus());

        verifyNoInteractions(downloader, s3Client, photoRepository);
    }

    @Test
    void missingVisibilityReturnsBadRequest() {
        PhotoUploadFromUrlRequest request =
                new PhotoUploadFromUrlRequest(IMAGE_URL, null);

        PhotoUploadException exception = assertThrows(
                PhotoUploadException.class,
                () -> service.uploadFromUrl(
                        USER_ID, USER_ID, request));

        assertEquals(HttpStatus.BAD_REQUEST, exception.getStatus());

        verifyNoInteractions(downloader, s3Client, photoRepository);
    }

    @Test
    void databaseFailureDeletesUploadedS3Object() {
        when(downloader.download(IMAGE_URL))
                .thenReturn(
                        new RemoteImageDownloader.DownloadedImage(
                                new byte[] {1, 2, 3},
                                "image/jpeg"));

        when(currentUserProvider.getCurrentAccessToken())
                .thenReturn("test-access-token");

        when(cognitoUserService.getUserName(
                "test-access-token", USER_ID))
                .thenReturn("홍길동");

        when(folderService.getOrCreateFolder(USER_ID, "홍길동"))
                .thenReturn(new Folder(
                        USER_ID, USER_ID,
                        "홍길동", "홍길동",
                        "2026-10-16T00:00:00Z"));

        doThrow(new RuntimeException("DB save failed"))
                .when(photoRepository).save(any(Photo.class));

        PhotoUploadFromUrlRequest request =
                new PhotoUploadFromUrlRequest(
                        IMAGE_URL,
                        PhotoVisibility.PRIVATE);

        assertThrows(
                RuntimeException.class,
                () -> service.uploadFromUrl(
                        USER_ID, USER_ID, request));

        verify(s3Client).putObject(
                any(PutObjectRequest.class),
                any(RequestBody.class));

        verify(s3Client).deleteObject(
                any(DeleteObjectRequest.class));
    }

    @Test
    void s3FailureDoesNotSavePhotoMetadata() {
        when(downloader.download(IMAGE_URL))
                .thenReturn(
                        new RemoteImageDownloader.DownloadedImage(
                                new byte[] {1, 2, 3},
                                "image/jpeg"));

        when(currentUserProvider.getCurrentAccessToken())
                .thenReturn("test-access-token");

        when(cognitoUserService.getUserName(
                "test-access-token", USER_ID))
                .thenReturn("홍길동");

        when(folderService.getOrCreateFolder(USER_ID, "홍길동"))
                .thenReturn(new Folder(
                        USER_ID, USER_ID,
                        "홍길동", "홍길동",
                        "2026-10-16T00:00:00Z"));

        when(s3Client.putObject(
                any(PutObjectRequest.class),
                any(RequestBody.class)))
                .thenThrow(new RuntimeException("S3 upload failed"));

        PhotoUploadFromUrlRequest request =
                new PhotoUploadFromUrlRequest(
                        IMAGE_URL,
                        PhotoVisibility.PRIVATE);

        assertThrows(
                RuntimeException.class,
                () -> service.uploadFromUrl(
                        USER_ID, USER_ID, request));

        verify(photoRepository, never()).save(any(Photo.class));
    }
}
