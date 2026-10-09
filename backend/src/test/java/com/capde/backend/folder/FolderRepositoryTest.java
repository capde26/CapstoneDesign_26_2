package com.capde.backend.folder;

import org.junit.jupiter.api.Test;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.Mockito.*;

class FolderRepositoryTest {

    private final DynamoDbClient dynamoDbClient =
            mock(DynamoDbClient.class);

    private final FolderRepository folderRepository =
            new FolderRepository(
                    dynamoDbClient,
                    "test-folder-table"
            );

    @Test
    void saveStoresFolderFields() {
        Folder folder = new Folder(
                "user-123",
                "user-123",
                "user-123",
                "user-123",
                "2026-10-09T00:00:00Z"
        );

        folderRepository.save(folder);

        var captor = forClass(PutItemRequest.class);

        verify(dynamoDbClient).putItem(captor.capture());

        PutItemRequest request = captor.getValue();

        assertEquals(
                "test-folder-table",
                request.tableName()
        );

        Map<String, AttributeValue> item =
                request.item();

        assertEquals("user-123", item.get("folderId").s());
        assertEquals("user-123", item.get("ownerId").s());
        assertEquals("user-123", item.get("ownerName").s());
        assertEquals("user-123", item.get("folderName").s());
        assertEquals(
                "2026-10-09T00:00:00Z",
                item.get("createdAt").s()
        );
    }

    @Test
    void findByIdReturnsFolder() {
        Map<String, AttributeValue> item = Map.of(
                "folderId", stringValue("user-123"),
                "ownerId", stringValue("user-123"),
                "ownerName", stringValue("user-123"),
                "folderName", stringValue("user-123"),
                "createdAt", stringValue("2026-10-09T00:00:00Z")
        );

        when(dynamoDbClient.getItem(any(GetItemRequest.class)))
                .thenReturn(
                        GetItemResponse.builder()
                                .item(item)
                                .build()
                );

        Optional<Folder> result =
                folderRepository.findById("user-123");

        assertTrue(result.isPresent());
        assertEquals("user-123", result.get().getFolderId());
        assertEquals("user-123", result.get().getOwnerId());
        assertEquals("user-123", result.get().getOwnerName());
        assertEquals("user-123", result.get().getFolderName());
    }

    @Test
    void findByIdReturnsEmptyWhenFolderDoesNotExist() {
        when(dynamoDbClient.getItem(any(GetItemRequest.class)))
                .thenReturn(
                        GetItemResponse.builder()
                                .item(Map.of())
                                .build()
                );

        Optional<Folder> result =
                folderRepository.findById("user-123");

        assertTrue(result.isEmpty());
    }

    private AttributeValue stringValue(String value) {
        return AttributeValue.builder()
                .s(value)
                .build();
    }
}