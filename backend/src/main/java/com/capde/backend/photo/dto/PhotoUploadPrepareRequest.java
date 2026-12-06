package com.capde.backend.photo.dto;

import com.capde.backend.photo.domain.PhotoVisibility;

public record PhotoUploadPrepareRequest(
        PhotoVisibility visibility,
        String contentType,
        long size
) {
}