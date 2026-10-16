
package com.capde.backend.photo;

import com.capde.backend.photo.domain.Photo;
import com.capde.backend.photo.domain.PhotoStatus;
import com.capde.backend.photo.domain.PhotoVisibility;
import com.capde.backend.photo.repository.PhotoRepository;
import com.capde.backend.folder.Folder;
import com.capde.backend.folder.FolderRepository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;

import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;

import java.net.URI;
import java.util.Optional;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;

@SpringBootTest(properties = {
                "spring.security.oauth2.resourceserver.jwt.issuer-uri=test-issuer",
                "cognito.client-id=test-client-id",
                "AWS_REGION=ap-northeast-2",
                "S3_BUCKET_NAME=test-bucket",
                "DYNAMODB_FOLDERS_TABLE_NAME=test-folders",
                "DYNAMODB_PHOTOS_TABLE_NAME=test-photos"
})
@AutoConfigureMockMvc
class PhotoDetailAccessRegressionTest {

        @Autowired
        private MockMvc mockMvc;

        @MockitoBean
        private JwtDecoder jwtDecoder;

        @MockitoBean
        private S3Client s3Client;

        @MockitoBean
        private PhotoRepository photoRepository;

        @MockitoBean
        private S3Presigner s3Presigner;

        @MockitoBean
        private FolderRepository folderRepository;

        @Test
        void ownerCanAccessPrivatePhoto() throws Exception {
                mockUser("owner-token", "user-1");
                mockPhoto(PhotoVisibility.PRIVATE);
                mockPresignedUrl();

                mockMvc.perform(get("/api/photos/photo-1")
                                .header("Authorization", "Bearer owner-token"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.photoId").value("photo-1"));

                verify(s3Presigner).presignGetObject(
                                any(GetObjectPresignRequest.class));
        }

        @Test
        void nonOwnerCannotAccessPrivatePhoto() throws Exception {
                mockUser("other-token", "user-2");
                mockPhoto(PhotoVisibility.PRIVATE);

                mockMvc.perform(get("/api/photos/photo-1")
                                .header("Authorization", "Bearer other-token"))
                                .andExpect(status().isForbidden());

                verifyNoInteractions(s3Presigner);
        }

        @Test
        void nonOwnerCanAccessMembersPhoto() throws Exception {
                mockUser("other-token", "user-2");
                mockPhoto(PhotoVisibility.MEMBERS);
                mockPresignedUrl();

                mockMvc.perform(get("/api/photos/photo-1")
                                .header("Authorization", "Bearer other-token"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.photoId").value("photo-1"));

                verify(s3Presigner).presignGetObject(
                                any(GetObjectPresignRequest.class));
        }

        private void mockUser(String token, String userId) {
                Jwt jwt = Jwt.withTokenValue(token)
                                .header("alg", "RS256")
                                .subject(userId)
                                .claim("token_use", "access")
                                .claim("client_id", "test-client-id")
                                .build();

                when(jwtDecoder.decode(token)).thenReturn(jwt);
        }

        private void mockPhoto(PhotoVisibility visibility) {
                Photo photo = new Photo(
                                "photo-1",
                                "user-1",
                                "user-1",
                                "user-1",
                                "user-1/photo-1",
                                visibility,
                                PhotoStatus.READY,
                                "image/jpeg",
                                1024L,
                                "2026-10-09T00:00:00Z",
                                "2026-10-09T00:00:00Z#photo-1");

                when(photoRepository.findById("photo-1"))
                                .thenReturn(Optional.of(photo));
        }

        private void mockPresignedUrl() throws Exception {
                PresignedGetObjectRequest presignedRequest = mock(PresignedGetObjectRequest.class);

                when(presignedRequest.url())
                                .thenReturn(
                                                URI.create("https://example.com/image").toURL());

                when(s3Presigner.presignGetObject(
                                any(GetObjectPresignRequest.class)))
                                .thenReturn(presignedRequest);
        }

        @Test
        void ownerCanDownloadPrivatePhoto() throws Exception {
                mockUser("owner-token", "user-1");
                mockPhoto(PhotoVisibility.PRIVATE);
                mockPresignedUrl();

                mockMvc.perform(get("/api/photos/photo-1/download-url")
                                .header("Authorization", "Bearer owner-token"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.photoId").value("photo-1"))
                                .andExpect(jsonPath("$.downloadUrl")
                                                .value("https://example.com/image"));

                verify(s3Presigner).presignGetObject(
                                any(GetObjectPresignRequest.class));
        }

        @Test
        void ownerCanDownloadMembersPhoto() throws Exception {
                mockUser("owner-token", "user-1");
                mockPhoto(PhotoVisibility.MEMBERS);
                mockPresignedUrl();

                mockMvc.perform(get("/api/photos/photo-1/download-url")
                                .header("Authorization", "Bearer owner-token"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.photoId").value("photo-1"));
        }

        @Test
        void nonOwnerCannotDownloadPrivatePhoto() throws Exception {
                mockUser("other-token", "user-2");
                mockPhoto(PhotoVisibility.PRIVATE);

                mockMvc.perform(get("/api/photos/photo-1/download-url")
                                .header("Authorization", "Bearer other-token"))
                                .andExpect(status().isForbidden());

                verifyNoInteractions(s3Presigner);
        }

        @Test
        void nonOwnerCanDownloadMembersPhoto() throws Exception {
                mockUser("other-token", "user-2");
                mockPhoto(PhotoVisibility.MEMBERS);
                mockPresignedUrl();

                mockMvc.perform(get("/api/photos/photo-1/download-url")
                                .header("Authorization", "Bearer other-token"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.photoId").value("photo-1"))
                                .andExpect(jsonPath("$.downloadUrl")
                                                .value("https://example.com/image"));
        }

        @Test
        void ownerCanChangePrivateToMembers() throws Exception {
                mockUser("owner-token", "user-1");
                mockPhoto(PhotoVisibility.PRIVATE);

                mockMvc.perform(patch("/api/photos/photo-1")
                                .header("Authorization", "Bearer owner-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visibility\":\"MEMBERS\"}"))
                                .andExpect(status().isOk());

                verify(photoRepository).save(argThat(photo -> photo.getVisibility() == PhotoVisibility.MEMBERS));
        }

        @Test
        void ownerCanChangeMembersToPrivate() throws Exception {
                mockUser("owner-token", "user-1");
                mockPhoto(PhotoVisibility.MEMBERS);

                mockMvc.perform(patch("/api/photos/photo-1")
                                .header("Authorization", "Bearer owner-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visibility\":\"PRIVATE\"}"))
                                .andExpect(status().isOk());

                verify(photoRepository).save(argThat(photo -> photo.getVisibility() == PhotoVisibility.PRIVATE));
        }

        @Test
        void nonOwnerCannotChangePrivatePhoto() throws Exception {
                mockUser("other-token", "user-2");
                mockPhoto(PhotoVisibility.PRIVATE);

                mockMvc.perform(patch("/api/photos/photo-1")
                                .header("Authorization", "Bearer other-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visibility\":\"MEMBERS\"}"))
                                .andExpect(status().isForbidden());

                verify(photoRepository, never()).save(any(Photo.class));
        }

        @Test
        void nonOwnerCannotChangeMembersPhoto() throws Exception {
                mockUser("other-token", "user-2");
                mockPhoto(PhotoVisibility.MEMBERS);

                mockMvc.perform(patch("/api/photos/photo-1")
                                .header("Authorization", "Bearer other-token")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("{\"visibility\":\"PRIVATE\"}"))
                                .andExpect(status().isForbidden());

                verify(photoRepository, never()).save(any(Photo.class));
        }

        @Test
        void ownerCanDeletePrivatePhoto() throws Exception {
                mockUser("owner-token", "user-1");
                mockPhoto(PhotoVisibility.PRIVATE);

                mockMvc.perform(delete("/api/photos/photo-1")
                                .header("Authorization", "Bearer owner-token"))
                                .andExpect(status().isOk());

                verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
                verify(photoRepository).deleteById("photo-1");
        }

        @Test
        void ownerCanDeleteMembersPhoto() throws Exception {
                mockUser("owner-token", "user-1");
                mockPhoto(PhotoVisibility.MEMBERS);

                mockMvc.perform(delete("/api/photos/photo-1")
                                .header("Authorization", "Bearer owner-token"))
                                .andExpect(status().isOk());

                verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
                verify(photoRepository).deleteById("photo-1");
        }

        @Test
        void nonOwnerCannotDeletePrivatePhoto() throws Exception {
                mockUser("other-token", "user-2");
                mockPhoto(PhotoVisibility.PRIVATE);

                mockMvc.perform(delete("/api/photos/photo-1")
                                .header("Authorization", "Bearer other-token"))
                                .andExpect(status().isForbidden());

                verifyNoInteractions(s3Client);
                verify(photoRepository, never()).deleteById(any());
        }

        @Test
        void nonOwnerCannotDeleteMembersPhoto() throws Exception {
                mockUser("other-token", "user-2");
                mockPhoto(PhotoVisibility.MEMBERS);

                mockMvc.perform(delete("/api/photos/photo-1")
                                .header("Authorization", "Bearer other-token"))
                                .andExpect(status().isForbidden());

                verifyNoInteractions(s3Client);
                verify(photoRepository, never()).deleteById(any());
        }

        private void mockFolderPhoto(PhotoVisibility visibility) {
                Folder folder = new Folder(
                                "user-1",
                                "user-1",
                                "user-1",
                                "user-1",
                                "2026-10-09T00:00:00Z");

                when(folderRepository.findById("user-1"))
                                .thenReturn(Optional.of(folder));

                when(photoRepository.findPhotoIdsByFolderId("user-1"))
                                .thenReturn(List.of("photo-1"));

                mockPhoto(visibility);
        }

        @Test
        void ownerCanListPrivatePhoto() throws Exception {
                mockUser("owner-token", "user-1");
                mockFolderPhoto(PhotoVisibility.PRIVATE);
                mockPresignedUrl();

                mockMvc.perform(get("/api/folders/user-1/photos")
                                .header("Authorization", "Bearer owner-token"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$..photoId").value(hasItem("photo-1")));

                verify(s3Presigner).presignGetObject(
                                any(GetObjectPresignRequest.class));
        }

        @Test
        void ownerCanListMembersPhoto() throws Exception {
                mockUser("owner-token", "user-1");
                mockFolderPhoto(PhotoVisibility.MEMBERS);
                mockPresignedUrl();

                mockMvc.perform(get("/api/folders/user-1/photos")
                                .header("Authorization", "Bearer owner-token"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$..photoId").value(hasItem("photo-1")));

                verify(s3Presigner).presignGetObject(
                                any(GetObjectPresignRequest.class));
        }

        @Test
        void nonOwnerCannotListPrivatePhoto() throws Exception {
                mockUser("other-token", "user-2");
                mockFolderPhoto(PhotoVisibility.PRIVATE);

                mockMvc.perform(get("/api/folders/user-1/photos")
                                .header("Authorization", "Bearer other-token"))
                                .andExpect(status().isOk())
                                .andExpect(content().string(
                                                not(containsString("\"photoId\":\"photo-1\""))));

                verifyNoInteractions(s3Presigner);
        }

        @Test
        void nonOwnerCanListMembersPhoto() throws Exception {
                mockUser("other-token", "user-2");
                mockFolderPhoto(PhotoVisibility.MEMBERS);
                mockPresignedUrl();

                mockMvc.perform(get("/api/folders/user-1/photos")
                                .header("Authorization", "Bearer other-token"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$..photoId").value(hasItem("photo-1")));

                verify(s3Presigner).presignGetObject(
                                any(GetObjectPresignRequest.class));
        }

        @Test
        void ownerCanAccessMembersPhoto() throws Exception {
                mockUser("owner-token", "user-1");
                mockPhoto(PhotoVisibility.MEMBERS);
                mockPresignedUrl();

                mockMvc.perform(get("/api/photos/photo-1")
                                .header("Authorization", "Bearer owner-token"))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.photoId").value("photo-1"))
                                .andExpect(jsonPath("$.visibility").value("MEMBERS"));

                verify(s3Presigner).presignGetObject(
                                any(GetObjectPresignRequest.class));
        }

}
