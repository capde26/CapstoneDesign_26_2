
package com.capde.backend.folder;

import com.capde.backend.auth.CognitoUserService;
import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.folder.dto.FolderListResponse;
import com.capde.backend.photo.PhotoListService;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class FolderListServiceTest {

        private FolderRepository folderRepository;
        private FolderService folderService;
        private CognitoUserService cognitoUserService;
        private CurrentUserProvider currentUserProvider;
        private FolderListService folderListService;
        private PhotoListService photoListService;

        @BeforeEach
        void setUp() {
                folderRepository = mock(FolderRepository.class);
                folderService = new FolderService(folderRepository);
                cognitoUserService = mock(CognitoUserService.class);
                currentUserProvider = mock(CurrentUserProvider.class);
                photoListService = mock(PhotoListService.class);

                folderListService = new FolderListService(
                                folderRepository,
                                folderService,
                                cognitoUserService,
                                currentUserProvider,
                                photoListService);

                when(currentUserProvider.getCurrentUserId())
                                .thenReturn("user-123");

                when(currentUserProvider.getCurrentAccessToken())
                                .thenReturn("test-access-token");

                when(cognitoUserService.getUserName(
                                "test-access-token", "user-123"))
                                .thenReturn("홍길동");
        }

        @Test
        void getFoldersReturnsAllFolders() {
                Folder folder1 = new Folder(
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123",
                                "2026-10-09T00:00:00Z");

                Folder folder2 = new Folder(
                                "user-456",
                                "user-456",
                                "김철수",
                                "김철수",
                                "2026-10-09T01:00:00Z");

                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.of(folder1));

                when(folderRepository.findAll())
                                .thenReturn(List.of(folder1, folder2));

                FolderListResponse response = folderListService.getFolders();

                assertEquals(2, response.folders().size());

                // 본인 폴더의 이름 동기화
                assertEquals("user-123",
                                response.folders().get(0).folderId());
                assertEquals("홍길동",
                                response.folders().get(0).ownerName());
                assertEquals("홍길동",
                                response.folders().get(0).folderName());

                // 타인 폴더는 변경되지 않음
                assertEquals("user-456",
                                response.folders().get(1).folderId());
                assertEquals("김철수",
                                response.folders().get(1).ownerName());

                verify(folderRepository).save(folder1);
                verify(folderRepository, never()).save(folder2);
        }

        @Test
        void createsOwnFolderWhenNoFoldersExist() {
                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.empty());

                when(folderRepository.findAll())
                                .thenReturn(List.of());

                FolderListResponse response = folderListService.getFolders();

                // 폴더가 없더라도 본인 폴더가 생성되어 반환됨
                assertEquals(1, response.folders().size());

                assertEquals("user-123",
                                response.folders().get(0).folderId());
                assertEquals("user-123",
                                response.folders().get(0).ownerId());
                assertEquals("홍길동",
                                response.folders().get(0).ownerName());
                assertEquals("홍길동",
                                response.folders().get(0).folderName());

                // 실제로 저장을 요청했는지 확인
                ArgumentCaptor<Folder> captor = ArgumentCaptor.forClass(Folder.class);

                verify(folderRepository).save(captor.capture());

                Folder savedFolder = captor.getValue();

                assertEquals("user-123", savedFolder.getFolderId());
                assertEquals("user-123", savedFolder.getOwnerId());
                assertEquals("홍길동", savedFolder.getOwnerName());
                assertEquals("홍길동", savedFolder.getFolderName());
        }

        @Test
        void sameNameDoesNotSaveAgain() {
                Folder ownFolder = new Folder(
                                "user-123",
                                "user-123",
                                "홍길동",
                                "홍길동",
                                "2026-10-09T00:00:00Z");

                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.of(ownFolder));

                when(folderRepository.findAll())
                                .thenReturn(List.of(ownFolder));

                FolderListResponse response = folderListService.getFolders();

                assertEquals(1, response.folders().size());
                assertEquals("홍길동",
                                response.folders().get(0).ownerName());

                // 이미 이름이 일치하면 다시 저장하지 않음
                verify(folderRepository, never()).save(any());
        }

        @Test
        void doesNotUpdateOtherUsersFolder() {
                Folder otherFolder = new Folder(
                                "user-456",
                                "user-456",
                                "김철수",
                                "김철수",
                                "2026-10-09T00:00:00Z");

                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.empty());

                when(folderRepository.findAll())
                                .thenReturn(List.of(otherFolder));

                FolderListResponse response = folderListService.getFolders();

                // 타인 폴더 + 새로 생성된 본인 폴더
                assertEquals(2, response.folders().size());

                assertEquals("user-456",
                                response.folders().get(0).folderId());
                assertEquals("김철수",
                                response.folders().get(0).ownerName());

                assertEquals("user-123",
                                response.folders().get(1).folderId());
                assertEquals("홍길동",
                                response.folders().get(1).ownerName());

                // 타인 폴더를 수정하지 않음
                verify(folderRepository, never()).save(otherFolder);
        }

        @Test
        void returnsOwnFolderEvenWhenScanDoesNotContainIt() {
                Folder ownFolder = new Folder(
                                "user-123",
                                "user-123",
                                "홍길동",
                                "홍길동",
                                "2026-10-09T00:00:00Z");

                Folder otherFolder = new Folder(
                                "user-456",
                                "user-456",
                                "김철수",
                                "김철수",
                                "2026-10-09T01:00:00Z");

                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.of(ownFolder));

                // DynamoDB Scan 결과에 본인 폴더가 없는 상황
                when(folderRepository.findAll())
                                .thenReturn(List.of(otherFolder));

                FolderListResponse response = folderListService.getFolders();

                assertEquals(2, response.folders().size());

                assertEquals("user-456",
                                response.folders().get(0).folderId());

                assertEquals("user-123",
                                response.folders().get(1).folderId());
                assertEquals("홍길동",
                                response.folders().get(1).folderName());

                // 이미 존재하는 폴더를 재생성하지 않음
                verify(folderRepository, never()).save(any());
        }

        @Test
        void getFoldersIncludesRepresentativeThumbnail() {
                Folder ownFolder = new Folder(
                                "user-123",
                                "user-123",
                                "홍길동",
                                "홍길동",
                                "2026-10-09T00:00:00Z");

                when(folderRepository.findById("user-123"))
                                .thenReturn(Optional.of(ownFolder));

                when(folderRepository.findAll())
                                .thenReturn(List.of(ownFolder));

                when(photoListService.getRepresentativeThumbnailUrl("user-123"))
                                .thenReturn("https://example.com/thumbnail");

                FolderListResponse response = folderListService.getFolders();

                assertEquals(1, response.folders().size());

                assertEquals(
                                "https://example.com/thumbnail",
                                response.folders().get(0).thumbnailUrl());

                verify(photoListService)
                                .getRepresentativeThumbnailUrl("user-123");
        }

}
