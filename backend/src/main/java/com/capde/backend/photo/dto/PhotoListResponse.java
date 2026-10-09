package com.capde.backend.photo.dto;

import java.util.List;

public record PhotoListResponse(
        List<PhotoListItemResponse> photos
) {
}