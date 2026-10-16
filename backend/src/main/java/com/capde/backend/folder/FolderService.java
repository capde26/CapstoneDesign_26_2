
package com.capde.backend.folder;

import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class FolderService {

    private final FolderRepository folderRepository;

    public FolderService(FolderRepository folderRepository) {
        this.folderRepository = folderRepository;
    }

    // 기존 호출 방식 유지
    public Folder getOrCreateFolder(String userId) {
        return folderRepository.findById(userId)
                .orElseGet(() -> createFolder(userId, userId));
    }

    // Cognito name을 사용하는 호출 방식
    public Folder getOrCreateFolder(String userId, String userName) {
        String displayName = userName == null || userName.isBlank()
                ? userId
                : userName;

        return folderRepository.findById(userId)
                .map(folder -> updateFolderNames(folder, userId, displayName))
                .orElseGet(() -> createFolder(userId, displayName));
    }

    private Folder updateFolderNames(
            Folder folder,
            String userId,
            String displayName) {

        if (!userId.equals(folder.getOwnerId())) {
            throw new IllegalStateException(
                    "폴더 소유자 정보가 일치하지 않습니다.");
        }

        if (!displayName.equals(folder.getOwnerName())
                || !displayName.equals(folder.getFolderName())) {

            folder.setOwnerName(displayName);
            folder.setFolderName(displayName);

            folderRepository.save(folder);
        }

        return folder;
    }

    private Folder createFolder(String userId, String displayName) {
        String createdAt = Instant.now().toString();

        Folder folder = new Folder(
                userId,
                userId,
                displayName,
                displayName,
                createdAt);

        folderRepository.save(folder);

        return folder;
    }
}
