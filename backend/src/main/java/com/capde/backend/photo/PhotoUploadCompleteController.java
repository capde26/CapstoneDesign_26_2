package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/photos")
public class PhotoUploadCompleteController {

    private final PhotoUploadCompleteService photoUploadCompleteService;
    private final CurrentUserProvider currentUserProvider;

    public PhotoUploadCompleteController(
            PhotoUploadCompleteService photoUploadCompleteService,
            CurrentUserProvider currentUserProvider
    ) {
        this.photoUploadCompleteService = photoUploadCompleteService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/{photoId}/complete")
    public ResponseEntity<Void> completeUpload(
            @PathVariable String photoId
    ) {
        String currentUserId = currentUserProvider.getCurrentUserId();

        photoUploadCompleteService.completeUpload(
                currentUserId,
                photoId
        );

        return ResponseEntity.ok().build();
    }
}