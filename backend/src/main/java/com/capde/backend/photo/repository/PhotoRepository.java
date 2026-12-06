package com.capde.backend.photo.repository;

import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import org.springframework.stereotype.Repository;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;

@Repository
public class PhotoRepository {

    private final DynamoDbClient dynamoDbClient;
    private final String tableName;

    @Autowired
    public PhotoRepository(DynamoDbClient dynamoDbClient) {
        this(
                dynamoDbClient,
                System.getenv("DYNAMODB_PHOTOS_TABLE_NAME"));
    }

    PhotoRepository(DynamoDbClient dynamoDbClient, String tableName) {
        this.dynamoDbClient = dynamoDbClient;
        this.tableName = tableName;
    }

    public void save(Photo photo) {
        Map<String, AttributeValue> item = new HashMap<>();

        item.put("photoId", stringValue(photo.getPhotoId()));
        item.put("ownerId", stringValue(photo.getOwnerId()));
        item.put("uploaderId", stringValue(photo.getUploaderId()));
        item.put("folderId", stringValue(photo.getFolderId()));
        item.put("objectKey", stringValue(photo.getObjectKey()));
        item.put("visibility", stringValue(photo.getVisibility().name()));
        item.put("status", stringValue(photo.getStatus().name()));
        item.put("contentType", stringValue(photo.getContentType()));
        item.put("size", numberValue(photo.getSize()));
        item.put("createdAt", stringValue(photo.getCreatedAt()));
        item.put("createdAtPhotoId", stringValue(photo.getCreatedAtPhotoId()));

        PutItemRequest request = PutItemRequest.builder()
                .tableName(tableName)
                .item(item)
                .build();

        dynamoDbClient.putItem(request);
    }

    public Optional<Photo> findById(String photoId) {
        Map<String, AttributeValue> key = Map.of(
                "photoId", stringValue(photoId));

        GetItemRequest request = GetItemRequest.builder()
                .tableName(tableName)
                .key(key)
                .consistentRead(true)
                .build();

        Map<String, AttributeValue> item = dynamoDbClient.getItem(request).item();

        if (item == null || item.isEmpty()) {
            return Optional.empty();
        }

        return Optional.of(toPhoto(item));
    }

    public List<String> findPhotoIdsByFolderId(String folderId) {

        QueryRequest request = QueryRequest.builder()
                .tableName(tableName)
                .indexName("byFolderCreatedAt")
                .keyConditionExpression("folderId = :folderId")
                .expressionAttributeValues(Map.of(
                        ":folderId", stringValue(folderId)))
                .scanIndexForward(false)
                .build();

        QueryResponse response = dynamoDbClient.query(request);

        return response.items().stream()
                .map(item -> item.get("photoId").s())
                .toList();
    }

    public void deleteById(String photoId) {
        Map<String, AttributeValue> key = Map.of("photoId", stringValue(photoId));

        DeleteItemRequest request = DeleteItemRequest.builder()
                .tableName(tableName)
                .key(key)
                .build();

        dynamoDbClient.deleteItem(request);
    }

    private Photo toPhoto(Map<String, AttributeValue> item) {
        return new Photo(
                item.get("photoId").s(),
                item.get("ownerId").s(),
                item.get("uploaderId").s(),
                item.get("folderId").s(),
                item.get("objectKey").s(),
                PhotoVisibility.valueOf(item.get("visibility").s()),
                PhotoStatus.valueOf(item.get("status").s()),
                item.get("contentType").s(),
                Long.valueOf(item.get("size").n()),
                item.get("createdAt").s(),
                item.get("createdAtPhotoId").s());
    }

    private AttributeValue stringValue(String value) {
        return AttributeValue.builder()
                .s(value)
                .build();
    }

    private AttributeValue numberValue(Long value) {
        return AttributeValue.builder()
                .n(String.valueOf(value))
                .build();
    }
}