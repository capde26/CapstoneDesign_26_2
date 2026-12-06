package com.capde.backend.photo;

import com.capde.backend.common.audit.PresignedUrlAudit;

import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.dto.PhotoDetailResponse;
import com.capde.backend.photo.dto.PhotoDownloadUrlResponse;
import com.capde.backend.photo.repository.PhotoRepository;
import com.capde.backend.common.logging.AccessDecisionLogger;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;

import java.time.Duration;

@Service
public class PhotoDetailService {

        private final PhotoRepository photoRepository;
        private final S3Presigner s3Presigner;
        private final String bucketName;
        private final AccessDecisionLogger accessDecisionLogger;

        public PhotoDetailService(
                        PhotoRepository photoRepository,
                        S3Presigner s3Presigner,
                        AccessDecisionLogger accessDecisionLogger,
                        @Value("${S3_BUCKET_NAME}") String bucketName) {
                this.photoRepository = photoRepository;
                this.s3Presigner = s3Presigner;
                this.bucketName = bucketName;
                this.accessDecisionLogger = accessDecisionLogger;
        }

        public PhotoDetailResponse getPhotoDetail(
                        String currentUserId,
                        String photoId) {
                Photo photo = getAccessiblePhoto(
                                currentUserId,
                                photoId);

                String imageUrl = createPresignedGetUrl(
                                photo.getObjectKey(),
                                Duration.ofMinutes(15));

                return new PhotoDetailResponse(
                                photo.getPhotoId(),
                                imageUrl,
                                photo.getFolderId(),
                                photo.getVisibility(),
                                photo.getUploaderId(),
                                photo.getCreatedAt());
        }

        public PhotoDownloadUrlResponse getDownloadUrl(String currentUserId, String photoId) {
                Photo photo = getAccessiblePhoto(currentUserId, photoId);

                String downloadUrl = createPresignedDownloadUrl(
                                photo.getObjectKey(),
                                photo.getPhotoId(),
                                photo.getContentType(),
                                Duration.ofMinutes(5));

                return new PhotoDownloadUrlResponse(
                                photo.getPhotoId(),
                                downloadUrl);
        }

        private Photo getAccessiblePhoto(
                        String currentUserId,
                        String photoId) {

                Photo photo = photoRepository.findById(photoId)
                                .orElseThrow(() -> {
                                        accessDecisionLogger.log(
                                                        currentUserId,
                                                        photoId,
                                                        null,
                                                        null,
                                                        "DENY",
                                                        "PHOTO_NOT_FOUND");

                                        return new PhotoAccessException(
                                                        HttpStatus.NOT_FOUND,
                                                        "사진을 찾을 수 없습니다.");
                                });

                if (photo.getStatus() != PhotoStatus.READY) {
                        accessDecisionLogger.log(
                                        currentUserId,
                                        photoId,
                                        photo.getOwnerId(),
                                        photo.getVisibility() != null
                                                        ? photo.getVisibility().name()
                                                        : null,
                                        "DENY",
                                        "PHOTO_NOT_READY");

                        throw new PhotoAccessException(
                                        HttpStatus.NOT_FOUND,
                                        "사진을 찾을 수 없습니다.");
                }

                boolean isOwner = currentUserId.equals(photo.getOwnerId());

                if (!isOwner
                                && photo.getVisibility() != PhotoVisibility.MEMBERS) {

                        accessDecisionLogger.log(
                                        currentUserId,
                                        photoId,
                                        photo.getOwnerId(),
                                        photo.getVisibility() != null
                                                        ? photo.getVisibility().name()
                                                        : null,
                                        "DENY",
                                        "PRIVATE_NON_OWNER");

                        throw new PhotoAccessException(
                                        HttpStatus.FORBIDDEN,
                                        "이 사진에 접근할 권한이 없습니다.");
                }

                accessDecisionLogger.log(
                                currentUserId,
                                photoId,
                                photo.getOwnerId(),
                                photo.getVisibility() != null
                                                ? photo.getVisibility().name()
                                                : null,
                                "ALLOW",
                                isOwner
                                                ? "OWNER_ACCESS"
                                                : "MEMBERS_ACCESS");

                return photo;
        }

        private String createPresignedDownloadUrl(
                        String objectKey,
                        String photoId,
                        String contentType,
                        Duration duration) {

                String extension = switch (contentType) {
                        case "image/jpeg" -> ".jpg";
                        case "image/png" -> ".png";
                        default -> throw new IllegalStateException(
                                        "지원하지 않는 사진 형식입니다.");
                };

                GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                                .bucket(bucketName)
                                .key(objectKey)
                                .responseContentDisposition(
                                                "attachment; filename=\"" + photoId + extension + "\"")
                                .build();

                GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                                .signatureDuration(duration)
                                .getObjectRequest(getObjectRequest)
                                .build();

                String url = s3Presigner.presignGetObject(presignRequest)
                                .url()
                                .toString();

                PresignedUrlAudit.issued(
                                PresignedUrlAudit.Purpose.DOWNLOAD,
                                objectKey,
                                duration);

                return url;
        }

        private String createPresignedGetUrl(
                        String objectKey,
                        Duration duration) {

                GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                                .bucket(bucketName)
                                .key(objectKey)
                                .build();

                GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                                .signatureDuration(duration)
                                .getObjectRequest(getObjectRequest)
                                .build();

                String url = s3Presigner
                                .presignGetObject(presignRequest)
                                .url()
                                .toString();
                PresignedUrlAudit.issued(PresignedUrlAudit.Purpose.DETAIL, objectKey, duration);
                return url;
        }

}