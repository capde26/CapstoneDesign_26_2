package com.capde.backend.photo;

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
    private final String bucketName;

    public PhotoDeleteService(
            PhotoRepository photoRepository,
            S3Client s3Client,
            @Value("${S3_BUCKET_NAME}") String bucketName) {
        this.photoRepository = photoRepository;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
    }

    public void deletePhoto(
            String currentUserId,
            String photoId) {

        Photo photo = photoRepository.findById(photoId)
                .orElseThrow(() -> new PhotoAccessException(
                        HttpStatus.NOT_FOUND,
                        "사진을 찾을 수 없습니다."));

        if (!currentUserId.equals(photo.getOwnerId())) {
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
    }
}