package com.capde.backend.folder;

public class Folder {

    private String folderId;
    private String ownerId;
    private String ownerName;
    private String folderName;
    private String createdAt;

    public Folder() {
    }

    public Folder(
            String folderId,
            String ownerId,
            String ownerName,
            String folderName,
            String createdAt
    ) {
        this.folderId = folderId;
        this.ownerId = ownerId;
        this.ownerName = ownerName;
        this.folderName = folderName;
        this.createdAt = createdAt;
    }

    public String getFolderId() {
        return folderId;
    }

    public void setFolderId(String folderId) {
        this.folderId = folderId;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public String getOwnerName() {
        return ownerName;
    }

    public void setOwnerName(String ownerName) {
        this.ownerName = ownerName;
    }

    public String getFolderName() {
        return folderName;
    }

    public void setFolderName(String folderName) {
        this.folderName = folderName;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }
}