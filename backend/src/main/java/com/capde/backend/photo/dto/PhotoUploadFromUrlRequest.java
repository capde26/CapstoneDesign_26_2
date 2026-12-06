package com.capde.backend.photo.dto;

import com.capde.backend.photo.domain.PhotoVisibility;

public record PhotoUploadFromUrlRequest(
        String imageUrl,
        PhotoVisibility visibility
) {
}