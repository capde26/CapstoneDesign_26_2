package com.capde.backend.photo;

import com.capde.backend.photo.dto.PhotoDeleteResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/photos")
public class PhotoDeleteController {

    private final PhotoDeleteService photoDeleteService;

    public PhotoDeleteController(PhotoDeleteService photoDeleteService) {
        this.photoDeleteService = photoDeleteService;
    }

    @DeleteMapping("/{photoId}")
    public ResponseEntity<PhotoDeleteResponse> deletePhoto(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String photoId) {

        String currentUserId = jwt.getSubject();

        photoDeleteService.deletePhoto(
                currentUserId,
                photoId);

        return ResponseEntity.ok(
                new PhotoDeleteResponse("사진이 삭제되었습니다."));
    }
}