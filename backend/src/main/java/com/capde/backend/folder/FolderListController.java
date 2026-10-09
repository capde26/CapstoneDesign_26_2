package com.capde.backend.folder;

import com.capde.backend.folder.dto.FolderListResponse;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/folders")
public class FolderListController {

    private final FolderListService folderListService;

    public FolderListController(FolderListService folderListService) {
        this.folderListService = folderListService;
    }

    @GetMapping
    public ResponseEntity<FolderListResponse> getFolders() {
        return ResponseEntity.ok(
                folderListService.getFolders()
        );
    }
}