package com.capde.backend.folder;

import com.capde.backend.folder.dto.FolderListItemResponse;
import com.capde.backend.folder.dto.FolderListResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=test-issuer",
        "cognito.client-id=test-client-id",
        "AWS_REGION=ap-northeast-2",
        "S3_BUCKET_NAME=test-photo-bucket",
        "DYNAMODB_FOLDERS_TABLE_NAME=test-folder-table",
        "DYNAMODB_PHOTOS_TABLE_NAME=test-photo-table"
})
@AutoConfigureMockMvc
class FolderListControllerTest {

    @Autowired
    MockMvc mockMvc;

    @MockitoBean
    FolderListService folderListService;

    @MockitoBean
    JwtDecoder jwtDecoder;

    @BeforeEach
    void setUp() {
        Jwt jwt = new Jwt(
                "test-token",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                Map.of(
                        "sub", "user-123",
                        "client_id", "test-client-id",
                        "token_use", "access"
                )
        );

        when(jwtDecoder.decode("test-token"))
                .thenReturn(jwt);
    }

    @Test
    void getFoldersReturns200() throws Exception {

        FolderListResponse response =
                new FolderListResponse(
                        List.of(
                                new FolderListItemResponse(
                                        "user-123",
                                        "user-123",
                                        "user-123",
                                        "user-123",
                                        "2026-10-09T00:00:00Z",
                                        null
                                )
                        )
                );

        when(folderListService.getFolders())
                .thenReturn(response);

        mockMvc.perform(
                        get("/api/folders")
                                .header(
                                        "Authorization",
                                        "Bearer test-token"
                                )
                )
                .andExpect(status().isOk())
                .andExpect(
                        jsonPath("$.folders[0].folderId")
                                .value("user-123")
                )
                .andExpect(
                        jsonPath("$.folders[0].ownerName")
                                .value("user-123")
                );
    }

    @Test
    void getFoldersWithoutTokenReturns401() throws Exception {

        mockMvc.perform(
                        get("/api/folders")
                )
                .andExpect(status().isUnauthorized());
    }
}