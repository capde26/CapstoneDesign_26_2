package com.capde.backend.photo.dto;

import com.capde.backend.photo.domain.PhotoVisibility;

public record PhotoDetailResponse(
        String photoId,
        String imageUrl,
        String folderId,
        PhotoVisibility visibility,
        String uploaderId,
        String createdAt
) {
}