package com.capde.backend.folder;

import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class FolderService {

    private final FolderRepository folderRepository;

    public FolderService(FolderRepository folderRepository) {
        this.folderRepository = folderRepository;
    }

    public Folder getOrCreateFolder(String userId) {
        return folderRepository.findById(userId)
                .orElseGet(() -> createFolder(userId));
    }

    private Folder createFolder(String userId) {
        String createdAt = Instant.now().toString();

        Folder folder = new Folder(
                userId,
                userId,
                userId,
                userId,
                createdAt
        );

        folderRepository.save(folder);

        return folder;
    }
}