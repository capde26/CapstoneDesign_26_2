package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.photo.dto.PhotoUploadPrepareRequest;
import com.capde.backend.photo.dto.PhotoUploadPrepareResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
public class PhotoUploadController {

    private final PhotoUploadService photoUploadService;
    private final CurrentUserProvider currentUserProvider;

    public PhotoUploadController(
            PhotoUploadService photoUploadService,
            CurrentUserProvider currentUserProvider
    ) {
        this.photoUploadService = photoUploadService;
        this.currentUserProvider = currentUserProvider;
    }

    @PostMapping("/folders/{folderId}/photos/prepare")
    public ResponseEntity<PhotoUploadPrepareResponse> prepareUpload(
            @PathVariable String folderId,
            @RequestBody PhotoUploadPrepareRequest request
    ) {
        String currentUserId =
                currentUserProvider.getCurrentUserId();

        PhotoUploadPrepareResponse response =
                photoUploadService.prepareUpload(
                        currentUserId,
                        folderId,
                        request
                );

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }
}