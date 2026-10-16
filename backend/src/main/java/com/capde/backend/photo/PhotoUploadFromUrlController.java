
package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.photo.dto.PhotoUploadFromUrlRequest;
import com.capde.backend.photo.dto.PhotoUploadFromUrlResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/folders/{folderId}/photos")
public class PhotoUploadFromUrlController {

    private final PhotoUploadFromUrlService photoUploadFromUrlService;
    private final CurrentUserProvider currentUserProvider;

    public PhotoUploadFromUrlController(
            PhotoUploadFromUrlService photoUploadFromUrlService,
            CurrentUserProvider currentUserProvider) {

        this.photoUploadFromUrlService = photoUploadFromUrlService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/url")
    public ResponseEntity<PhotoUploadFromUrlResponse> uploadFromUrl(
            @PathVariable String folderId,
            @RequestBody PhotoUploadFromUrlRequest request) {

        String currentUserId = currentUserProvider.getCurrentUserId();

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
