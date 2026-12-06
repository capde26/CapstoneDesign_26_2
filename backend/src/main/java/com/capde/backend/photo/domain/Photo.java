package com.capde.backend.photo.domain;

public class Photo {

    private String photoId;
    private String ownerId;
    private String uploaderId;
    private String folderId;
    private String objectKey;

    private PhotoVisibility visibility;
    private PhotoStatus status;

    private String contentType;
    private Long size;

    private String createdAt;
    private String createdAtPhotoId;

    public Photo() {
    }

    public Photo(
            String photoId,
            String ownerId,
            String uploaderId,
            String folderId,
            String objectKey,
            PhotoVisibility visibility,
            PhotoStatus status,
            String contentType,
            Long size,
            String createdAt,
            String createdAtPhotoId
    ) {
        this.photoId = photoId;
        this.ownerId = ownerId;
        this.uploaderId = uploaderId;
        this.folderId = folderId;
        this.objectKey = objectKey;
        this.visibility = visibility;
        this.status = status;
        this.contentType = contentType;
        this.size = size;
        this.createdAt = createdAt;
        this.createdAtPhotoId = createdAtPhotoId;
    }

    public String getPhotoId() {
        return photoId;
    }

    public void setPhotoId(String photoId) {
        this.photoId = photoId;
    }

    public String getOwnerId() {
        return ownerId;
    }

    public void setOwnerId(String ownerId) {
        this.ownerId = ownerId;
    }

    public String getUploaderId() {
        return uploaderId;
    }

    public void setUploaderId(String uploaderId) {
        this.uploaderId = uploaderId;
    }

    public String getFolderId() {
        return folderId;
    }

    public void setFolderId(String folderId) {
        this.folderId = folderId;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public void setObjectKey(String objectKey) {
        this.objectKey = objectKey;
    }

    public PhotoVisibility getVisibility() {
        return visibility;
    }

    public void setVisibility(PhotoVisibility visibility) {
        this.visibility = visibility;
    }

    public PhotoStatus getStatus() {
        return status;
    }

    public void setStatus(PhotoStatus status) {
        this.status = status;
    }

    public String getContentType() {
        return contentType;
    }

    public void setContentType(String contentType) {
        this.contentType = contentType;
    }

    public Long getSize() {
        return size;
    }

    public void setSize(Long size) {
        this.size = size;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public String getCreatedAtPhotoId() {
        return createdAtPhotoId;
    }

    public void setCreatedAtPhotoId(String createdAtPhotoId) {
        this.createdAtPhotoId = createdAtPhotoId;
    }
}