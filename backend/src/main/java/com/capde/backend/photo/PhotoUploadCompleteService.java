package com.capde.backend.photo;

import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.repository.PhotoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import software.amazon.awssdk.services.s3.model.S3Exception;

@Service
public class PhotoUploadCompleteService {

    private static final long MAX_FILE_SIZE = 10L * 1024 * 1024;
    private static final String ALLOWED_CONTENT_TYPE = "image/jpeg";

    private final PhotoRepository photoRepository;
    private final S3Client s3Client;
    private final String bucketName;

    public PhotoUploadCompleteService(
            PhotoRepository photoRepository,
            S3Client s3Client,
            @org.springframework.beans.factory.annotation.Value("${S3_BUCKET_NAME}") String bucketName
    ) {
        this.photoRepository = photoRepository;
        this.s3Client = s3Client;
        this.bucketName = bucketName;
    }

    public void completeUpload(String currentUserId, String photoId) {

        Photo photo = photoRepository.findById(photoId)
                .orElseThrow(() -> new PhotoUploadCompleteException(
                        HttpStatus.NOT_FOUND,
                        null,
                        "사진을 찾을 수 없습니다."
                ));

        if (!currentUserId.equals(photo.getOwnerId())) {
            throw new PhotoUploadCompleteException(
                    HttpStatus.FORBIDDEN,
                    null,
                    "이 사진의 업로드를 완료할 권한이 없습니다."
            );
        }

        if (photo.getStatus() == PhotoStatus.READY) {
            throw new PhotoUploadCompleteException(
                    HttpStatus.CONFLICT,
                    null,
                    "이미 업로드 완료된 사진입니다."
            );
        }

        if (photo.getStatus() != PhotoStatus.PENDING) {
            throw new PhotoUploadCompleteException(
                    HttpStatus.CONFLICT,
                    null,
                    "현재 상태에서는 업로드를 완료할 수 없습니다."
            );
        }

        HeadObjectResponse object;

        try {
            object = s3Client.headObject(
                    HeadObjectRequest.builder()
                            .bucket(bucketName)
                            .key(photo.getObjectKey())
                            .build()
            );
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                photoRepository.deleteById(photo.getPhotoId());

                throw new PhotoUploadCompleteException(
                        HttpStatus.BAD_REQUEST,
                        "UPLOAD_NOT_COMPLETED",
                        "업로드가 완료되지 않았거나 파일 검증에 실패했습니다."
                );
            }

            throw e;
        }

        String actualContentType = object.contentType();
        Long actualSize = object.contentLength();

        if (!ALLOWED_CONTENT_TYPE.equals(actualContentType)) {
            deleteInvalidUpload(photo);

            throw new PhotoUploadCompleteException(
                    HttpStatus.BAD_REQUEST,
                    "UPLOAD_NOT_COMPLETED",
                    "업로드가 완료되지 않았거나 파일 검증에 실패했습니다."
            );
        }

        if (actualSize == null || actualSize <= 0) {
            deleteInvalidUpload(photo);

            throw new PhotoUploadCompleteException(
                    HttpStatus.BAD_REQUEST,
                    "UPLOAD_NOT_COMPLETED",
                    "업로드가 완료되지 않았거나 파일 검증에 실패했습니다."
            );
        }

        if (actualSize > MAX_FILE_SIZE) {
            deleteInvalidUpload(photo);

            throw new PhotoUploadCompleteException(
                    HttpStatus.CONTENT_TOO_LARGE,
                    null,
                    "업로드 파일 크기는 10MB를 초과할 수 없습니다."
            );
        }

        photo.setContentType(actualContentType);
        photo.setSize(actualSize);
        photo.setStatus(PhotoStatus.READY);

        photoRepository.save(photo);
    }

    private void deleteInvalidUpload(Photo photo) {

        s3Client.deleteObject(
                DeleteObjectRequest.builder()
                        .bucket(bucketName)
                        .key(photo.getObjectKey())
                        .build()
        );

        photoRepository.deleteById(photo.getPhotoId());
    }
}