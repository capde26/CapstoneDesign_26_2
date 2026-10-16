
package com.capde.backend.photo;

import com.capde.backend.auth.CognitoUserService;
import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.folder.Folder;
import com.capde.backend.folder.FolderService;
import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.dto.PhotoUploadFromUrlRequest;
import com.capde.backend.photo.dto.PhotoUploadFromUrlResponse;
import com.capde.backend.photo.repository.PhotoRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.time.Instant;
import java.util.UUID;

@Service
public class PhotoUploadFromUrlService {

    private final RemoteImageDownloader remoteImageDownloader;
    private final PhotoRepository photoRepository;
    private final FolderService folderService;
    private final CognitoUserService cognitoUserService;
    private final CurrentUserProvider currentUserProvider;
    private final S3Client s3Client;
    private final String bucketName;

    public PhotoUploadFromUrlService(
            RemoteImageDownloader remoteImageDownloader,
            PhotoRepository photoRepository,
            FolderService folderService,
            CognitoUserService cognitoUserService,
            CurrentUserProvider currentUserProvider,
            S3Client s3Client,
            @Value("${S3_BUCKET_NAME}") String bucketName) {

        this.remoteImageDownloader = remoteImageDownloader;
        this.photoRepository = photoRepository;
        this.folderService = folderService;
        this.cognitoUserService = cognitoUserService;
        this.currentUserProvider = currentUserProvider;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
    }

    public PhotoUploadFromUrlResponse uploadFromUrl(
            String currentUserId,
            String folderId,
            PhotoUploadFromUrlRequest request) {

        // 본인 폴더에만 업로드 가능
        if (!currentUserId.equals(folderId)) {
            throw new PhotoUploadException(
                    HttpStatus.FORBIDDEN,
                    null,
                    "본인 폴더에만 사진을 업로드할 수 있습니다.");
        }

        if (request == null || request.visibility() == null) {
            throw new PhotoUploadException(
                    HttpStatus.BAD_REQUEST,
                    null,
                    "공개 범위가 필요합니다.");
        }

        // URL 검증, 이미지 다운로드, 파일 형식 및 10MB 제한 검사
        RemoteImageDownloader.DownloadedImage image =
                remoteImageDownloader.download(request.imageUrl());

        // Cognito 사용자 이름을 이용해 폴더 확인
        String userName = cognitoUserService.getUserName(
                currentUserProvider.getCurrentAccessToken(),
                currentUserId);

        Folder folder = folderService.getOrCreateFolder(
                currentUserId,
                userName);

        String photoId = UUID.randomUUID().toString();
        String objectKey = currentUserId + "/" + photoId;
        String createdAt = Instant.now().toString();

        Photo photo = new Photo(
                photoId,
                currentUserId,
                currentUserId,
                folder.getFolderId(),
                objectKey,
                request.visibility(),
                PhotoStatus.READY,
                image.contentType(),
                (long) image.bytes().length,
                createdAt,
                createdAt + "#" + photoId
        );

        // S3에 이미지 파일 저장
        s3Client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucketName)
                        .key(objectKey)
                        .contentType(image.contentType())
                        .build(),
                RequestBody.fromBytes(image.bytes())
        );

        // S3 저장에 성공한 뒤 DynamoDB 등록
        try {
            photoRepository.save(photo);
        } catch (RuntimeException e) {

            // DB 저장 실패 시 S3에 남은 이미지 정리
            try {
                s3Client.deleteObject(
                        DeleteObjectRequest.builder()
                                .bucket(bucketName)
                                .key(objectKey)
                                .build()
                );
            } catch (RuntimeException cleanupException) {
                e.addSuppressed(cleanupException);
            }

            throw e;
        }

        return new PhotoUploadFromUrlResponse(photoId);
    }
}
