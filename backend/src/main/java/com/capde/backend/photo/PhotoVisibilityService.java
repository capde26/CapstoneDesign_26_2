package com.capde.backend.photo;

import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.repository.PhotoRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class PhotoVisibilityService {

    private final PhotoRepository photoRepository;

    public PhotoVisibilityService(PhotoRepository photoRepository) {
        this.photoRepository = photoRepository;
    }

    public void updateVisibility(
            String currentUserId,
            String photoId,
            PhotoVisibility visibility) {

        if (visibility == null) {
            throw new PhotoAccessException(
                    HttpStatus.BAD_REQUEST,
                    "공개 범위가 올바르지 않습니다.");
        }

        Photo photo = photoRepository.findById(photoId)
                .orElseThrow(() -> new PhotoAccessException(
                        HttpStatus.NOT_FOUND,
                        "사진을 찾을 수 없습니다."));

        if (!currentUserId.equals(photo.getOwnerId())) {
            throw new PhotoAccessException(
                    HttpStatus.FORBIDDEN,
                    "이 사진을 수정할 권한이 없습니다.");
        }

        if (photo.getStatus() != PhotoStatus.READY) {
            throw new PhotoAccessException(
                    HttpStatus.CONFLICT,
                    "현재 상태에서는 공개 범위를 변경할 수 없습니다.");
        }

        if (photo.getVisibility() == visibility) {
            return;
        }

        photo.setVisibility(visibility);
        photoRepository.save(photo);
    }
}