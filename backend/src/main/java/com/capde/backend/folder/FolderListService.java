
package com.capde.backend.folder;

import com.capde.backend.auth.CognitoUserService;
import com.capde.backend.auth.CurrentUserProvider;
import com.capde.backend.folder.dto.FolderListItemResponse;
import com.capde.backend.folder.dto.FolderListResponse;
import com.capde.backend.photo.PhotoListService;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
public class FolderListService {

    private final FolderRepository folderRepository;
    private final FolderService folderService;
    private final CognitoUserService cognitoUserService;
    private final CurrentUserProvider currentUserProvider;
    private final PhotoListService photoListService;

    public FolderListService(
            FolderRepository folderRepository,
            FolderService folderService,
            CognitoUserService cognitoUserService,
            CurrentUserProvider currentUserProvider,
            PhotoListService photoListService) {

        this.folderRepository = folderRepository;
        this.folderService = folderService;
        this.cognitoUserService = cognitoUserService;
        this.currentUserProvider = currentUserProvider;
        this.photoListService = photoListService;
    }

    public FolderListResponse getFolders() {

        String currentUserId = currentUserProvider.getCurrentUserId();

        String userName = cognitoUserService.getUserName(
                currentUserProvider.getCurrentAccessToken(),
                currentUserId);

        // 본인 폴더가 없으면 생성하고, 있으면 이름 동기화
        Folder ownFolder = folderService.getOrCreateFolder(
                currentUserId,
                userName);

        List<Folder> folders = new ArrayList<>(folderRepository.findAll());

        // 새로 생성된 폴더가 Scan 결과에 즉시 나타나지 않을 수도 있으므로 보완
        boolean ownFolderFound = false;

        for (int i = 0; i < folders.size(); i++) {
            if (currentUserId.equals(folders.get(i).getFolderId())) {
                folders.set(i, ownFolder);
                ownFolderFound = true;
                break;
            }
        }

        if (!ownFolderFound) {
            folders.add(ownFolder);
        }
        List<FolderListItemResponse> responses = folders.stream()
                .map(folder -> new FolderListItemResponse(
                        folder.getFolderId(),
                        folder.getOwnerId(),
                        folder.getOwnerName(),
                        folder.getFolderName(),
                        folder.getCreatedAt(),
                        photoListService.getRepresentativeThumbnailUrl(
                                folder.getFolderId())))
                .toList();

        return new FolderListResponse(responses);
    }
}
