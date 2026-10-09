package com.capde.backend.folder;

import com.capde.backend.folder.dto.FolderListResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class FolderListServiceTest {

    private FolderRepository folderRepository;
    private FolderListService folderListService;

    @BeforeEach
    void setUp() {
        folderRepository = mock(FolderRepository.class);
        folderListService = new FolderListService(folderRepository);
    }

    @Test
    void getFoldersReturnsAllFolders() {

        Folder folder1 = new Folder(
                "user-123",
                "user-123",
                "user-123",
                "user-123",
                "2026-10-09T00:00:00Z"
        );

        Folder folder2 = new Folder(
                "user-456",
                "user-456",
                "user-456",
                "user-456",
                "2026-10-09T01:00:00Z"
        );

        when(folderRepository.findAll())
                .thenReturn(List.of(folder1, folder2));

        FolderListResponse response =
                folderListService.getFolders();

        assertEquals(2, response.folders().size());

        assertEquals(
                "user-123",
                response.folders().get(0).folderId()
        );

        assertEquals(
                "user-456",
                response.folders().get(1).folderId()
        );
    }

    @Test
    void getFoldersReturnsEmptyListWhenNoFoldersExist() {

        when(folderRepository.findAll())
                .thenReturn(List.of());

        FolderListResponse response =
                folderListService.getFolders();

        assertEquals(0, response.folders().size());
    }
}