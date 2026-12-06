package com.capde.backend.photo.repository;

import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.dynamodb.DynamoDbClient;
import software.amazon.awssdk.services.dynamodb.model.PutItemRequest;
import software.amazon.awssdk.services.dynamodb.model.PutItemResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import software.amazon.awssdk.services.dynamodb.model.AttributeValue;
import software.amazon.awssdk.services.dynamodb.model.DeleteItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemRequest;
import software.amazon.awssdk.services.dynamodb.model.GetItemResponse;

import java.util.Map;

import software.amazon.awssdk.services.dynamodb.model.QueryRequest;
import software.amazon.awssdk.services.dynamodb.model.QueryResponse;

import java.util.List;

class PhotoRepositoryTest {

        private DynamoDbClient dynamoDbClient;
        private PhotoRepository photoRepository;

        @BeforeEach
        void setUp() {
                dynamoDbClient = mock(DynamoDbClient.class);
                photoRepository = new PhotoRepository(
                                dynamoDbClient,
                                "test-photo-table");
        }

        @Test
        void saveStoresPhotoMetadata() {
                Photo photo = new Photo(
                                "photo-123",
                                "user-123",
                                "user-123",
                                "user-123",
                                "user-123/photo-123",
                                PhotoVisibility.PRIVATE,
                                PhotoStatus.PENDING,
                                "image/jpeg",
                                1024L,
                                "2026-10-02T12:00:00Z",
                                "2026-10-02T12:00:00Z#photo-123");

                when(dynamoDbClient.putItem(any(PutItemRequest.class)))
                                .thenReturn(PutItemResponse.builder().build());

                photoRepository.save(photo);

                ArgumentCaptor<PutItemRequest> captor = ArgumentCaptor.forClass(PutItemRequest.class);

                verify(dynamoDbClient).putItem(captor.capture());

                PutItemRequest request = captor.getValue();

                assertEquals("test-photo-table", request.tableName());
                assertEquals("photo-123", request.item().get("photoId").s());
                assertEquals("user-123", request.item().get("ownerId").s());
                assertEquals("user-123", request.item().get("uploaderId").s());
                assertEquals("user-123", request.item().get("folderId").s());
                assertEquals("user-123/photo-123", request.item().get("objectKey").s());
                assertEquals("PRIVATE", request.item().get("visibility").s());
                assertEquals("PENDING", request.item().get("status").s());
                assertEquals("image/jpeg", request.item().get("contentType").s());
                assertEquals("1024", request.item().get("size").n());
                assertEquals(
                                "2026-10-02T12:00:00Z",
                                request.item().get("createdAt").s());
                assertEquals(
                                "2026-10-02T12:00:00Z#photo-123",
                                request.item().get("createdAtPhotoId").s());
        }

        @Test
        void findByIdReturnsPhoto() {
                Map<String, AttributeValue> item = Map.ofEntries(
                                Map.entry("photoId", AttributeValue.builder().s("photo-123").build()),
                                Map.entry("ownerId", AttributeValue.builder().s("user-123").build()),
                                Map.entry("uploaderId", AttributeValue.builder().s("user-123").build()),
                                Map.entry("folderId", AttributeValue.builder().s("user-123").build()),
                                Map.entry("objectKey", AttributeValue.builder().s("user-123/photo-123").build()),
                                Map.entry("visibility", AttributeValue.builder().s("PRIVATE").build()),
                                Map.entry("status", AttributeValue.builder().s("READY").build()),
                                Map.entry("contentType", AttributeValue.builder().s("image/jpeg").build()),
                                Map.entry("size", AttributeValue.builder().n("1024").build()),
                                Map.entry(
                                                "createdAt",
                                                AttributeValue.builder()
                                                                .s("2026-10-02T12:00:00Z")
                                                                .build()),
                                Map.entry(
                                                "createdAtPhotoId",
                                                AttributeValue.builder()
                                                                .s("2026-10-02T12:00:00Z#photo-123")
                                                                .build()));

                when(dynamoDbClient.getItem(any(GetItemRequest.class)))
                                .thenReturn(
                                                GetItemResponse.builder()
                                                                .item(item)
                                                                .build());

                Photo result = photoRepository.findById("photo-123")
                                .orElseThrow();

                assertEquals("photo-123", result.getPhotoId());
                assertEquals("user-123", result.getOwnerId());
                assertEquals("user-123", result.getUploaderId());
                assertEquals("user-123", result.getFolderId());
                assertEquals("user-123/photo-123", result.getObjectKey());
                assertEquals(PhotoVisibility.PRIVATE, result.getVisibility());
                assertEquals(PhotoStatus.READY, result.getStatus());
                assertEquals("image/jpeg", result.getContentType());
                assertEquals(1024L, result.getSize());
                assertEquals("2026-10-02T12:00:00Z", result.getCreatedAt());
                assertEquals(
                                "2026-10-02T12:00:00Z#photo-123",
                                result.getCreatedAtPhotoId());

                ArgumentCaptor<GetItemRequest> captor = ArgumentCaptor.forClass(GetItemRequest.class);

                verify(dynamoDbClient).getItem(captor.capture());

                GetItemRequest request = captor.getValue();

                assertEquals("test-photo-table", request.tableName());
                assertEquals("photo-123", request.key().get("photoId").s());
                assertEquals(true, request.consistentRead());
        }

        @Test
        void findPhotoIdsByFolderIdReturnsLatestFirst() {
                Map<String, AttributeValue> firstItem = Map.of(
                                "photoId", AttributeValue.builder().s("photo-2").build());

                Map<String, AttributeValue> secondItem = Map.of(
                                "photoId", AttributeValue.builder().s("photo-1").build());

                when(dynamoDbClient.query(any(QueryRequest.class)))
                                .thenReturn(
                                                QueryResponse.builder()
                                                                .items(List.of(firstItem, secondItem))
                                                                .build());

                List<String> result = photoRepository.findPhotoIdsByFolderId("user-123");

                assertEquals(
                                List.of("photo-2", "photo-1"),
                                result);

                ArgumentCaptor<QueryRequest> captor = ArgumentCaptor.forClass(QueryRequest.class);

                verify(dynamoDbClient).query(captor.capture());

                QueryRequest request = captor.getValue();

                assertEquals("test-photo-table", request.tableName());
                assertEquals("byFolderCreatedAt", request.indexName());
                assertEquals(false, request.scanIndexForward());
                assertEquals(
                                "user-123",
                                request.expressionAttributeValues()
                                                .get(":folderId")
                                                .s());
        }

        @Test
        void deleteByIdDeletesPhoto() {
                photoRepository.deleteById("photo-123");

                ArgumentCaptor<DeleteItemRequest> captor = ArgumentCaptor.forClass(DeleteItemRequest.class);

                verify(dynamoDbClient).deleteItem(captor.capture());

                DeleteItemRequest request = captor.getValue();

                assertEquals("test-photo-table", request.tableName());
                assertEquals(
                                "photo-123",
                                request.key().get("photoId").s());
        }

}