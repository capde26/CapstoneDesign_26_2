
package com.capde.backend.photo;

import com.capde.backend.common.logging.AccessDecisionLogger;
import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.repository.PhotoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class PhotoVisibilityService {

    private final PhotoRepository photoRepository;
    private final AccessDecisionLogger accessDecisionLogger;

    public PhotoVisibilityService(
            PhotoRepository photoRepository,
            AccessDecisionLogger accessDecisionLogger) {
        this.photoRepository = photoRepository;
        this.accessDecisionLogger = accessDecisionLogger;
    }

    public void updateVisibility(
            String currentUserId,
            String photoId,
            PhotoVisibility visibility) {

        if (visibility == null) {
            accessDecisionLogger.log(
                    currentUserId, photoId, null, null,
                    "DENY", "INVALID_VISIBILITY");

            throw new PhotoAccessException(
                    HttpStatus.BAD_REQUEST,
                    "공개 범위가 올바르지 않습니다.");
        }

        Photo photo = photoRepository.findById(photoId)
                .orElseThrow(() -> {
                    accessDecisionLogger.log(
                            currentUserId, photoId, null, null,
                            "DENY", "PHOTO_NOT_FOUND");

                    return new PhotoAccessException(
                            HttpStatus.NOT_FOUND,
                            "사진을 찾을 수 없습니다.");
                });

        String ownerId = photo.getOwnerId();
        String currentVisibility = photo.getVisibility() != null
                ? photo.getVisibility().name()
                : null;

        if (!currentUserId.equals(ownerId)) {
            accessDecisionLogger.log(
                    currentUserId, photoId, ownerId, currentVisibility,
                    "DENY", "NOT_OWNER");

            throw new PhotoAccessException(
                    HttpStatus.FORBIDDEN,
                    "이 사진을 수정할 권한이 없습니다.");
        }

        if (photo.getStatus() != PhotoStatus.READY) {
            accessDecisionLogger.log(
                    currentUserId, photoId, ownerId, currentVisibility,
                    "DENY", "PHOTO_NOT_READY");

            throw new PhotoAccessException(
                    HttpStatus.CONFLICT,
                    "현재 상태에서는 공개 범위를 변경할 수 없습니다.");
        }

        if (photo.getVisibility() == visibility) {
            accessDecisionLogger.log(
                    currentUserId, photoId, ownerId, currentVisibility,
                    "ALLOW", "OWNER_NO_CHANGE");
            return;
        }

        photo.setVisibility(visibility);
        photoRepository.save(photo);

        accessDecisionLogger.log(
                currentUserId, photoId, ownerId, visibility.name(),
                "ALLOW", "OWNER_UPDATED");
    }
}
