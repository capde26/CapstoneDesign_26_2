package com.capde.backend.photo.dto;

import com.capde.backend.photo.domain.PhotoVisibility;

public record PhotoListItemResponse(
        String photoId,
        String thumbnailUrl,
        PhotoVisibility visibility,
        String createdAt
) {
}