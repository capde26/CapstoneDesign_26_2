package com.capde.backend.folder;

import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FolderServiceTest {

        private final FolderRepository folderRepository = mock(FolderRepository.class);

        private final FolderService folderService = new FolderService(folderRepository);

        @Test
        void existingFolderIsReturned() {
                String userId = "user-123";

                Folder existingFolder = new Folder(
                                userId,
                                userId,
                                userId,
                                userId,
                                "2026-10-09T00:00:00Z");

                when(folderRepository.findById(userId))
                                .thenReturn(Optional.of(existingFolder));

                Folder result = folderService.getOrCreateFolder(userId);

                assertSame(existingFolder, result);
                verify(folderRepository, never()).save(any());
        }

        @Test
        void missingFolderIsCreated() {
                String userId = "user-123";

                when(folderRepository.findById(userId))
                                .thenReturn(Optional.empty());

                Folder result = folderService.getOrCreateFolder(userId);

                assertEquals(userId, result.getFolderId());
                assertEquals(userId, result.getOwnerId());
                assertEquals(userId, result.getOwnerName());
                assertEquals(userId, result.getFolderName());

                verify(folderRepository).save(any(Folder.class));
        }

        @Test
        void newFolderUsesCognitoName() {
                String userId = "user-123";

                when(folderRepository.findById(userId))
                                .thenReturn(Optional.empty());

                Folder result = folderService.getOrCreateFolder(
                                userId, "홍길동");

                assertEquals(userId, result.getFolderId());
                assertEquals(userId, result.getOwnerId());
                assertEquals("홍길동", result.getOwnerName());
                assertEquals("홍길동", result.getFolderName());

                verify(folderRepository).save(result);
        }

        @Test
        void existingFolderNamesAreUpdated() {
                String userId = "user-123";

                Folder existingFolder = new Folder(
                                userId,
                                userId,
                                userId,
                                userId,
                                "2026-10-09T00:00:00Z");

                when(folderRepository.findById(userId))
                                .thenReturn(Optional.of(existingFolder));

                Folder result = folderService.getOrCreateFolder(
                                userId, "홍길동");

                assertSame(existingFolder, result);
                assertEquals("홍길동", result.getOwnerName());
                assertEquals("홍길동", result.getFolderName());

                // 기존 식별자와 생성 시각은 유지
                assertEquals(userId, result.getFolderId());
                assertEquals(userId, result.getOwnerId());
                assertEquals("2026-10-09T00:00:00Z", result.getCreatedAt());

                verify(folderRepository).save(existingFolder);
        }

        @Test
        void sameCognitoNameDoesNotSaveAgain() {
                String userId = "user-123";

                Folder existingFolder = new Folder(
                                userId,
                                userId,
                                "홍길동",
                                "홍길동",
                                "2026-10-09T00:00:00Z");

                when(folderRepository.findById(userId))
                                .thenReturn(Optional.of(existingFolder));

                Folder result = folderService.getOrCreateFolder(
                                userId, "홍길동");

                assertSame(existingFolder, result);
                verify(folderRepository, never()).save(any());
        }

        @Test
        void blankCognitoNameFallsBackToUserId() {
                String userId = "user-123";

                when(folderRepository.findById(userId))
                                .thenReturn(Optional.empty());

                Folder result = folderService.getOrCreateFolder(
                                userId, "");

                assertEquals(userId, result.getOwnerName());
                assertEquals(userId, result.getFolderName());

                verify(folderRepository).save(result);
        }

}