package com.capde.backend.photo.dto;

public record PhotoDownloadUrlResponse (
    String photoId,
    String downloadUrl
) {
}
