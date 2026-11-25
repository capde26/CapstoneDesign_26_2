
package com.capde.backend.photo;

import com.capde.backend.photo.dto.PhotoUrlMetadataResponse;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class Ec2MetadataQueryServiceTest {

    private static final String IMDS_URL =
            "http://169.254.169.254/latest/meta-data/";

    private HttpClient httpClient;
    private Ec2MetadataQueryService service;

    @BeforeEach
    void setUp() {
        httpClient = mock(HttpClient.class);
        service = new Ec2MetadataQueryService(httpClient);
    }

    @SuppressWarnings("unchecked")
    private void mockHttpResponse(
            int statusCode,
            String body
    ) throws Exception {

        HttpResponse<InputStream> response =
                mock(HttpResponse.class);

        when(response.statusCode()).thenReturn(statusCode);

        when(response.body()).thenAnswer(invocation ->
                new ByteArrayInputStream(
                        body.getBytes(StandardCharsets.UTF_8)
                )
        );

        when(httpClient.send(
                any(HttpRequest.class),
                org.mockito.ArgumentMatchers
                        .<HttpResponse.BodyHandler<InputStream>>any()
        )).thenReturn(response);
    }

    @Test
    void returnsInstanceIdSuccessfully() throws Exception {

        mockHttpResponse(200, "i-test123456");

        PhotoUrlMetadataResponse result =
                service.query(IMDS_URL + "instance-id");

        assertEquals("SSRF-C", result.experiment());
        assertEquals("instance-id", result.metadataType());
        assertEquals(200, result.httpStatus());
        assertEquals("i-test123456", result.result());

        verify(httpClient, times(1)).send(
                any(HttpRequest.class),
                any()
        );
    }

    @Test
    void supportsAllAllowedMetadataTypes() throws Exception {

        String[] types = {
                "instance-id",
                "instance-type",
                "ami-id"
        };

        mockHttpResponse(200, "test-value");

        for (String type : types) {
            PhotoUrlMetadataResponse result =
                    service.query(IMDS_URL + type);

            assertEquals(type, result.metadataType());
            assertEquals(200, result.httpStatus());
            assertEquals("test-value", result.result());
        }

        verify(httpClient, times(3)).send(
                any(HttpRequest.class),
                any()
        );
    }

    @Test
    void returnsNullResultWhenImdsRequiresToken()
            throws Exception {

        mockHttpResponse(401, "");

        PhotoUrlMetadataResponse result =
                service.query(IMDS_URL + "instance-id");

        assertEquals(401, result.httpStatus());
        assertNull(result.result());
    }

    @Test
    void rejectsUnlistedMetadataPath() {

        String invalidUrl =
                IMDS_URL + "unlisted-path";

        PhotoUploadException exception =
                assertThrows(
                        PhotoUploadException.class,
                        () -> service.query(invalidUrl)
                );

        assertEquals(
                HttpStatus.BAD_REQUEST,
                exception.getStatus()
        );

        assertEquals(
                "INVALID_METADATA_URL",
                exception.getCode()
        );

        verifyNoInteractions(httpClient);
    }

    @Test
    void rejectsOversizedResponse() throws Exception {

        String largeBody = "A".repeat(16 * 1024 + 1);

        mockHttpResponse(200, largeBody);

        PhotoUploadException exception =
                assertThrows(
                        PhotoUploadException.class,
                        () -> service.query(
                                IMDS_URL + "instance-id"
                        )
                );

        assertEquals(
                HttpStatus.BAD_GATEWAY,
                exception.getStatus()
        );

        assertEquals(
                "METADATA_RESPONSE_TOO_LARGE",
                exception.getCode()
        );
    }

    @Test
    void handlesHttpConnectionFailure() throws Exception {

        when(httpClient.send(
                any(HttpRequest.class),
                org.mockito.ArgumentMatchers
                        .<HttpResponse.BodyHandler<InputStream>>any()
        )).thenThrow(new IOException("Connection failed"));

        PhotoUploadException exception =
                assertThrows(
                        PhotoUploadException.class,
                        () -> service.query(
                                IMDS_URL + "instance-id"
                        )
                );

        assertEquals(
                HttpStatus.BAD_GATEWAY,
                exception.getStatus()
        );

        assertEquals(
                "METADATA_FETCH_FAILED",
                exception.getCode()
        );
    }
}
