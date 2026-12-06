package com.capde.backend.folder.dto;

public record FolderListItemResponse(
        String folderId,
        String ownerId,
        String ownerName,
        String folderName,
        String createdAt,
        String thumbnailUrl
) {
}