package com.capde.backend.folder;

import com.capde.backend.folder.dto.FolderListItemResponse;
import com.capde.backend.folder.dto.FolderListResponse;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class FolderListService {

    private final FolderRepository folderRepository;

    public FolderListService(FolderRepository folderRepository) {
        this.folderRepository = folderRepository;
    }

    public FolderListResponse getFolders() {

        List<FolderListItemResponse> folders =
                folderRepository.findAll().stream()
                        .map(folder -> new FolderListItemResponse(
                                folder.getFolderId(),
                                folder.getOwnerId(),
                                folder.getOwnerName(),
                                folder.getFolderName(),
                                folder.getCreatedAt()
                        ))
                        .toList();

        return new FolderListResponse(folders);
    }
}