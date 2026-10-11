package com.capde.backend.photo;

import com.capde.backend.photo.dto.PhotoVisibilityUpdateRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/photos")
public class PhotoVisibilityController {

    private final PhotoVisibilityService photoVisibilityService;

    public PhotoVisibilityController(PhotoVisibilityService photoVisibilityService) {
        this.photoVisibilityService = photoVisibilityService;
    }

    @PatchMapping("/{photoId}")
    public ResponseEntity<Void> updateVisibility(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable String photoId,
            @RequestBody PhotoVisibilityUpdateRequest request) {

        String currentUserId = jwt.getSubject();

        photoVisibilityService.updateVisibility(
                currentUserId,
                photoId,
                request.visibility());

        return ResponseEntity.ok().build();
    }
}