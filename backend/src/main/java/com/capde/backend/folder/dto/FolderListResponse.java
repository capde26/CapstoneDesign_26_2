package com.capde.backend.folder.dto;

import java.util.List;

public record FolderListResponse(
        List<FolderListItemResponse> folders
) {
}