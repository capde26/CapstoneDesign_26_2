
package com.capde.backend.photo;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.junit.jupiter.api.Assertions.*;

class RemoteImageDownloaderTest {

    private final RemoteImageDownloader downloader =
            new RemoteImageDownloader();

    @Test
    void rejectsInvalidUrls() {
        String[] invalidUrls = {
                "",
                "not-a-url",
                "http://example.com/photo.png",
                "file:///etc/passwd",
                "https://localhost/photo.png",
                "https://example.local/photo.png",
                "https://example.internal/photo.png",
                "https://example.com:8080/photo.png",
                "https://user:password@example.com/photo.png",
                "https://example.com/photo.png#fragment"
        };

        for (String url : invalidUrls) {
            PhotoUploadException exception = assertThrows(
                    PhotoUploadException.class,
                    () -> downloader.download(url),
                    "거부해야 하는 URL: " + url
            );

            assertEquals(
                    HttpStatus.BAD_REQUEST,
                    exception.getStatus()
            );
        }
    }

    @Test
    void rejectsPrivateAndLocalIpAddresses() {
        String[] blockedUrls = {
                "https://127.0.0.1/photo.png",
                "https://10.0.0.1/photo.png",
                "https://172.16.0.1/photo.png",
                "https://192.168.1.1/photo.png",
                "https://169.254.169.254/latest/meta-data/",
                "https://100.64.0.1/photo.png",
                "https://0.0.0.0/photo.png",
                "https://[::1]/photo.png"
        };

        for (String url : blockedUrls) {
            PhotoUploadException exception = assertThrows(
                    PhotoUploadException.class,
                    () -> downloader.download(url),
                    "차단해야 하는 주소: " + url
            );

            assertEquals(
                    HttpStatus.BAD_REQUEST,
                    exception.getStatus()
            );

            assertEquals(
                    "INVALID_IMAGE_URL",
                    exception.getCode()
            );
        }
    }

    @Test
    void rejectsNullUrl() {
        PhotoUploadException exception = assertThrows(
                PhotoUploadException.class,
                () -> downloader.download(null)
        );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );
    }
}
