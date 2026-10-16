package com.capde.backend.photo;

import com.capde.backend.common.audit.PresignedUrlAudit;

import com.capde.backend.folder.Folder;
import com.capde.backend.folder.FolderService;
import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.dto.PhotoUploadPrepareRequest;
import com.capde.backend.photo.dto.PhotoUploadPrepareResponse;
import com.capde.backend.photo.repository.PhotoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
public class PhotoUploadService {

    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;
    private static final String ALLOWED_CONTENT_TYPE = "image/jpeg";

    private final PhotoRepository photoRepository;
    private final FolderService folderService;
    private final S3Presigner s3Presigner;
    private final String bucketName;

    public PhotoUploadService(
            PhotoRepository photoRepository,
            FolderService folderService,
            S3Presigner s3Presigner,
            @Value("${S3_BUCKET_NAME}") String bucketName
    ) {
        this.photoRepository = photoRepository;
        this.folderService = folderService;
        this.s3Presigner = s3Presigner;
        this.bucketName = bucketName;
    }

    public PhotoUploadPrepareResponse prepareUpload(
            String currentUserId,
            String folderId,
            PhotoUploadPrepareRequest request
    ) {
        if (!currentUserId.equals(folderId)) {
            throw new PhotoUploadException(
                HttpStatus.FORBIDDEN,
                null,
                "본인 폴더에만 사진을 업로드할 수 있습니다."
            );
        }

        validateRequest(request);

        Folder folder = folderService.getOrCreateFolder(currentUserId);

        String photoId = UUID.randomUUID().toString();
        String objectKey = currentUserId + "/" + photoId;
        String createdAt = Instant.now().toString();
        String createdAtPhotoId = createdAt + "#" + photoId;

        Photo photo = new Photo(
                photoId,
                currentUserId,
                currentUserId,
                folder.getFolderId(),
                objectKey,
                request.visibility(),
                PhotoStatus.PENDING,
                request.contentType(),
                request.size(),
                createdAt,
                createdAtPhotoId
        );

        photoRepository.save(photo);

        PutObjectRequest putObjectRequest = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(objectKey)
                .build();

        PutObjectPresignRequest presignRequest =
                PutObjectPresignRequest.builder()
                        .signatureDuration(Duration.ofMinutes(10))
                        .putObjectRequest(putObjectRequest)
                        .build();

        String uploadUrl =
                s3Presigner.presignPutObject(presignRequest)
                        .url()
                        .toString();

        PresignedUrlAudit.issued(PresignedUrlAudit.Purpose.UPLOAD, objectKey, Duration.ofMinutes(10));

        return new PhotoUploadPrepareResponse(
                photoId,
                uploadUrl
        );
    }

    private void validateRequest(PhotoUploadPrepareRequest request) {
        if (request.visibility() == null) {
                throw new PhotoUploadException(
                        HttpStatus.BAD_REQUEST,
                        null,
                        "공개 범위가 필요합니다."
            );
        }

        if (!ALLOWED_CONTENT_TYPE.equals(request.contentType())) {
            throw new PhotoUploadException(
                    HttpStatus.BAD_REQUEST,
                    "INVALID_FILE_TYPE",
                    "JPG 또는 JPEG 파일만 업로드할 수 있습니다."
            );
        }

        if (request.size() <= 0) {
            throw new PhotoUploadException(
                    HttpStatus.BAD_REQUEST,
                    null,
                    "파일 크기가 올바르지 않습니다."
            );
        }

        if (request.size() > MAX_FILE_SIZE) {
            throw new PhotoUploadException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    null,
                    "파일 크기는 10MB 이하여야 합니다."
            );
        }
    }
}