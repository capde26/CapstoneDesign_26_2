
package com.capde.backend.photo;

import com.capde.backend.common.logging.AccessDecisionLogger;
import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.repository.PhotoRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

@Service
public class PhotoDeleteService {

    private final PhotoRepository photoRepository;
    private final S3Client s3Client;
    private final AccessDecisionLogger accessDecisionLogger;
    private final String bucketName;

    public PhotoDeleteService(
            PhotoRepository photoRepository,
            S3Client s3Client,
            AccessDecisionLogger accessDecisionLogger,
            @Value("${S3_BUCKET_NAME}") String bucketName) {
        this.photoRepository = photoRepository;
        this.s3Client = s3Client;
        this.accessDecisionLogger = accessDecisionLogger;
        this.bucketName = bucketName;
    }

    public void deletePhoto(
            String currentUserId,
            String photoId) {

        Photo photo = photoRepository.findById(photoId)
                .orElseThrow(() -> {
                    accessDecisionLogger.log(
                            currentUserId, photoId, null, null,
                            "DENY", "PHOTO_NOT_FOUND");

                    return new PhotoAccessException(
                            HttpStatus.NOT_FOUND,
                            "사진을 찾을 수 없습니다.");
                });

        String ownerId = photo.getOwnerId();
        String visibility = photo.getVisibility() != null
                ? photo.getVisibility().name()
                : null;

        if (!currentUserId.equals(ownerId)) {
            accessDecisionLogger.log(
                    currentUserId, photoId, ownerId, visibility,
                    "DENY", "NOT_OWNER");

            throw new PhotoAccessException(
                    HttpStatus.FORBIDDEN,
                    "이 사진을 삭제할 권한이 없습니다.");
        }

        DeleteObjectRequest deleteObjectRequest = DeleteObjectRequest.builder()
                .bucket(bucketName)
                .key(photo.getObjectKey())
                .build();

        s3Client.deleteObject(deleteObjectRequest);

        photoRepository.deleteById(photoId);

        accessDecisionLogger.log(
                currentUserId, photoId, ownerId, visibility,
                "ALLOW", "OWNER_DELETED");
    }
}
