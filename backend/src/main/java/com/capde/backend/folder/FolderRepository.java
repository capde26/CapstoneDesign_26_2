package com.capde.backend.folder;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanRequest;
import software.amazon.awssdk.services.dynamodb.model.ScanResponse;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@Repository
public class FolderRepository {

    private final DynamoDbClient dynamoDbClient;
    private final String tableName;

    @Autowired
    public FolderRepository(DynamoDbClient dynamoDbClient) {
        this(
                dynamoDbClient,
                System.getenv("DYNAMODB_FOLDERS_TABLE_NAME"));
    }

    FolderRepository(DynamoDbClient dynamoDbClient, String tableName) {
        this.dynamoDbClient = dynamoDbClient;
        this.tableName = tableName;
    }

    public void save(Folder folder) {
        Map<String, AttributeValue> item = new HashMap<>();

        item.put("folderId", stringValue(folder.getFolderId()));
        item.put("ownerId", stringValue(folder.getOwnerId()));
        item.put("ownerName", stringValue(folder.getOwnerName()));
        item.put("folderName", stringValue(folder.getFolderName()));
        item.put("createdAt", stringValue(folder.getCreatedAt()));

        PutItemRequest request = PutItemRequest.builder()
                .tableName(tableName)
                .item(item)
                .build();

        dynamoDbClient.putItem(request);
    }

    public Optional<Folder> findById(String folderId) {
        Map<String, AttributeValue> key = Map.of(
                "folderId", stringValue(folderId));

        GetItemRequest request = GetItemRequest.builder()
                .tableName(tableName)
                .key(key)
                .consistentRead(true)
                .build();

        Map<String, AttributeValue> item = dynamoDbClient.getItem(request).item();

        if (item == null || item.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(toFolder(item));
    }

    public List<Folder> findAll() {
        ScanRequest request = ScanRequest.builder()
                .tableName(tableName)
                .build();

        ScanResponse response = dynamoDbClient.scan(request);

        return response.items().stream()
                .map(this::toFolder)
                .toList();
    }

    private Folder toFolder(Map<String, AttributeValue> item) {
        return new Folder(
                item.get("folderId").s(),
                item.get("ownerId").s(),
                item.get("ownerName").s(),
                item.get("folderName").s(),
                item.get("createdAt").s());
    }

    private AttributeValue stringValue(String value) {
        return AttributeValue.builder()
                .s(value)
                .build();
    }
}