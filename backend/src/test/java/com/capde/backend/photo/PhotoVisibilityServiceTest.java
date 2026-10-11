package com.capde.backend.photo;

import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.repository.PhotoRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class PhotoVisibilityServiceTest {

    private PhotoRepository photoRepository;
    private PhotoVisibilityService photoVisibilityService;

    @BeforeEach
    void setUp() {
        photoRepository = mock(PhotoRepository.class);
        photoVisibilityService = new PhotoVisibilityService(photoRepository);
    }

    @Test
    void ownerCanChangeVisibility() {
        Photo photo = mock(Photo.class);

        when(photoRepository.findById("photo-1"))
                .thenReturn(Optional.of(photo));
        when(photo.getOwnerId()).thenReturn("user-1");
        when(photo.getStatus()).thenReturn(PhotoStatus.READY);
        when(photo.getVisibility()).thenReturn(PhotoVisibility.PRIVATE);

        photoVisibilityService.updateVisibility(
                "user-1",
                "photo-1",
                PhotoVisibility.MEMBERS);

        verify(photo).setVisibility(PhotoVisibility.MEMBERS);
        verify(photoRepository).save(photo);
    }

    @Test
    void sameVisibilityReturnsSuccessWithoutSave() {
        Photo photo = mock(Photo.class);

        when(photoRepository.findById("photo-1"))
                .thenReturn(Optional.of(photo));
        when(photo.getOwnerId()).thenReturn("user-1");
        when(photo.getStatus()).thenReturn(PhotoStatus.READY);
        when(photo.getVisibility()).thenReturn(PhotoVisibility.PRIVATE);

        photoVisibilityService.updateVisibility(
                "user-1",
                "photo-1",
                PhotoVisibility.PRIVATE);

        verify(photo, never()).setVisibility(any());
        verify(photoRepository, never()).save(any());
    }

    @Test
    void nonOwnerCannotChangeVisibility() {
        Photo photo = mock(Photo.class);

        when(photoRepository.findById("photo-1"))
                .thenReturn(Optional.of(photo));
        when(photo.getOwnerId()).thenReturn("owner");

        assertThrows(
                PhotoAccessException.class,
                () -> photoVisibilityService.updateVisibility(
                        "other-user",
                        "photo-1",
                        PhotoVisibility.MEMBERS));

        verify(photoRepository, never()).save(any());
    }

    @Test
    void pendingPhotoCannotChangeVisibility() {
        Photo photo = mock(Photo.class);

        when(photoRepository.findById("photo-1"))
                .thenReturn(Optional.of(photo));
        when(photo.getOwnerId()).thenReturn("user-1");
        when(photo.getStatus()).thenReturn(PhotoStatus.PENDING);

        assertThrows(
                PhotoAccessException.class,
                () -> photoVisibilityService.updateVisibility(
                        "user-1",
                        "photo-1",
                        PhotoVisibility.MEMBERS));

        verify(photoRepository, never()).save(any());
    }

    @Test
    void missingPhotoReturnsError() {
        when(photoRepository.findById("photo-1"))
                .thenReturn(Optional.empty());

        assertThrows(
                PhotoAccessException.class,
                () -> photoVisibilityService.updateVisibility(
                        "user-1",
                        "photo-1",
                        PhotoVisibility.MEMBERS));
    }

    @Test
    void nullVisibilityReturnsError() {
        assertThrows(
                PhotoAccessException.class,
                () -> photoVisibilityService.updateVisibility(
                        "user-1",
                        "photo-1",
                        null));

        verifyNoInteractions(photoRepository);
    }
}