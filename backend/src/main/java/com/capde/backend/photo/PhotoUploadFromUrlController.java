
package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.photo.dto.PhotoUploadFromUrlRequest;
import com.capde.backend.photo.dto.PhotoUploadFromUrlResponse;
import com.capde.backend.photo.dto.PhotoUrlMetadataResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/folders/{folderId}/photos")
public class PhotoUploadFromUrlController {

    private final PhotoUploadFromUrlService photoUploadFromUrlService;
    private final Ec2MetadataQueryService ec2MetadataQueryService;
    private final CurrentUserProvider currentUserProvider;

    public PhotoUploadFromUrlController(
            PhotoUploadFromUrlService photoUploadFromUrlService,
            Ec2MetadataQueryService ec2MetadataQueryService,
            CurrentUserProvider currentUserProvider) {

        this.photoUploadFromUrlService = photoUploadFromUrlService;
        this.ec2MetadataQueryService = ec2MetadataQueryService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/url")
    public ResponseEntity<?> uploadFromUrl(
            @PathVariable String folderId,
            @RequestBody PhotoUploadFromUrlRequest request) {

        String currentUserId = currentUserProvider.getCurrentUserId();

        // 허용된 EC2 메타데이터 URL인지 확인
        if (request != null
                && Ec2MetadataType.fromImageUrl(request.imageUrl()).isPresent()) {

            // 기존의 본인 폴더 접근 권한 유지
            if (!currentUserId.equals(folderId)) {
                throw new PhotoUploadException(
                        HttpStatus.FORBIDDEN,
                        null,
                        "본인 폴더에만 사진을 업로드할 수 있습니다."
                );
            }

            if (request.visibility() == null) {
                throw new PhotoUploadException(
                        HttpStatus.BAD_REQUEST,
                        null,
                        "공개 범위가 필요합니다."
                );
            }

            // 허용된 비민감 EC2 메타데이터 조회
            PhotoUrlMetadataResponse response =
                    ec2MetadataQueryService.query(request.imageUrl());

            return ResponseEntity.ok(response);
        }

        // 기존 정상 이미지 업로드 처리
        PhotoUploadFromUrlResponse response =
                photoUploadFromUrlService.uploadFromUrl(
                        currentUserId,
                        folderId,
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}
