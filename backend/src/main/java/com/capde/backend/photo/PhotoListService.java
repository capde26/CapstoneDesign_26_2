package com.capde.backend.photo;

import com.capde.backend.common.audit.PresignedUrlAudit;

import com.capde.backend.folder.Folder;
import com.capde.backend.folder.FolderRepository;
import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.dto.PhotoListItemResponse;
import com.capde.backend.photo.repository.PhotoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import java.time.Instant;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Service
public class PhotoListService {

        private final PhotoRepository photoRepository;
        private final FolderRepository folderRepository;
        private final S3Presigner s3Presigner;
        private final String bucketName;
        private final S3Client s3Client;

        public PhotoListService(
                        PhotoRepository photoRepository,
                        FolderRepository folderRepository,
                        S3Presigner s3Presigner,
                        S3Client s3Client,
                        @Value("${S3_BUCKET_NAME}") String bucketName) {
                this.photoRepository = photoRepository;
                this.folderRepository = folderRepository;
                this.s3Presigner = s3Presigner;
                this.s3Client = s3Client;
                this.bucketName = bucketName;
        }

        public List<PhotoListItemResponse> getFolderPhotos(
                        String currentUserId,
                        String folderId) {
                Folder folder = folderRepository.findById(folderId)
                                .orElseThrow(() -> new PhotoListException(
                                                HttpStatus.NOT_FOUND,
                                                "폴더를 찾을 수 없습니다."));

                boolean isOwner = currentUserId.equals(folder.getOwnerId());

                List<String> photoIds = photoRepository.findPhotoIdsByFolderId(folderId);

                List<PhotoListItemResponse> result = new ArrayList<>();

                for (String photoId : photoIds) {
                        Photo photo = photoRepository.findById(photoId)
                                        .orElse(null);

                        if (photo == null) {
                                continue;
                        }

                        if (photo.getStatus() != PhotoStatus.READY) {
                                if (isExpiredPending(photo)) {
                                        deleteExpiredPending(photo);
                                }

                                continue;
                        }

                        if (!isOwner
                                        && photo.getVisibility() != PhotoVisibility.MEMBERS) {
                                continue;
                        }

                        String thumbnailUrl = createThumbnailUrl(photo.getObjectKey());

                        result.add(
                                        new PhotoListItemResponse(
                                                        photo.getPhotoId(),
                                                        thumbnailUrl,
                                                        photo.getVisibility(),
                                                        photo.getCreatedAt()));
                }

                return result;
        }

        private String createThumbnailUrl(String objectKey) {
                GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                                .bucket(bucketName)
                                .key(objectKey)
                                .build();

                GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                                .signatureDuration(Duration.ofMinutes(15))
                                .getObjectRequest(getObjectRequest)
                                .build();

                String url = s3Presigner
                                .presignGetObject(presignRequest)
                                .url()
                                .toString();
                PresignedUrlAudit.issued(PresignedUrlAudit.Purpose.THUMBNAIL, objectKey, Duration.ofMinutes(15));
                return url;
        }

        private boolean isExpiredPending(Photo photo) {
                Instant createdAt = Instant.parse(photo.getCreatedAt());
                Instant expirationTime = createdAt.plus(Duration.ofMinutes(10));

                return Instant.now().isAfter(expirationTime);
        }

        private void deleteExpiredPending(Photo photo) {
                DeleteObjectRequest deleteObjectRequest = DeleteObjectRequest.builder()
                                .bucket(bucketName)
                                .key(photo.getObjectKey())
                                .build();

                s3Client.deleteObject(deleteObjectRequest);

                photoRepository.deleteById(photo.getPhotoId());
        }

}