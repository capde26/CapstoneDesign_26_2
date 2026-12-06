package com.capde.backend.photo;

import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.photo.dto.PhotoListItemResponse;
import com.capde.backend.photo.dto.PhotoListResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
public class PhotoListController {

    private final PhotoListService photoListService;
    private final CurrentUserProvider currentUserProvider;

    public PhotoListController(
            PhotoListService photoListService,
            CurrentUserProvider currentUserProvider
    ) {
        this.photoListService = photoListService;
        this.currentUserProvider = currentUserProvider;
    }

    @GetMapping("/folders/{folderId}/photos")
    public ResponseEntity<PhotoListResponse> getFolderPhotos(
            @PathVariable String folderId
    ) {
        String currentUserId =
                currentUserProvider.getCurrentUserId();

        List<PhotoListItemResponse> photos =
                photoListService.getFolderPhotos(
                        currentUserId,
                        folderId
                );

        return ResponseEntity.ok(
                new PhotoListResponse(photos)
        );
    }
}