package com.capde.backend.photo.dto;

public record PhotoUploadPrepareResponse(
        String photoId,
        String uploadUrl
) {
}