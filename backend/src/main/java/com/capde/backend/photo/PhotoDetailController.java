package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.photo.dto.PhotoDetailResponse;
import com.capde.backend.photo.dto.PhotoDownloadUrlResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/photos")
public class PhotoDetailController {

    private final PhotoDetailService photoDetailService;
    private final CurrentUserProvider currentUserProvider;

    public PhotoDetailController(
            PhotoDetailService photoDetailService,
            CurrentUserProvider currentUserProvider
    ) {
        this.photoDetailService = photoDetailService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/{photoId}")
    public ResponseEntity<PhotoDetailResponse> getPhotoDetail(
            @PathVariable String photoId
    ) {
        String currentUserId =
                currentUserProvider.getCurrentUserId();

        PhotoDetailResponse response =
                photoDetailService.getPhotoDetail(
                        currentUserId,
                        photoId
                );

        return ResponseEntity.ok(response);
    }

    @GetMapping("/{photoId}/download-url")
    public ResponseEntity<PhotoDownloadUrlResponse> getDownloadUrl(
            @PathVariable String photoId
    ) {
        String currentUserId =
                currentUserProvider.getCurrentUserId();

        PhotoDownloadUrlResponse response =
                photoDetailService.getDownloadUrl(
                        currentUserId,
                        photoId
                );

        return ResponseEntity.ok(response);
    }
}