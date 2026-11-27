package com.capde.backend.photo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Ec2MetadataTypeTest {

    private static final String IMDS_URL =
            "http://169.254.169.254/latest/meta-data/";

    @Test
    void matchesHostForThreeMetadataTypes() {

        assertTrue(
                Ec2MetadataType.isExampleHost(
                        IMDS_URL + "instance-id"
                )
        );

        assertTrue(
                Ec2MetadataType.isExampleHost(
                        IMDS_URL + "instance-type"
                )
        );

        assertTrue(
                Ec2MetadataType.isExampleHost(
                        IMDS_URL + "ami-id"
                )
        );
    }

    @Test
    void rejectsDifferentHosts() {

        String[] invalidUrls = {
                "https://example.com/photo.jpg",
                "http://127.0.0.1/photo.jpg",
                "http://localhost/photo.jpg",
                "https://169.254.169.254.example.com/photo.jpg",
                "file:///etc/example"
        };

        for (String url : invalidUrls) {
            assertFalse(
                    Ec2MetadataType.isExampleHost(url),
                    "호스트가 일치하면 안 되는 URL: " + url
            );
        }
    }

    @Test
    void emptyAndRelativeUrlsReturnFalse() {

        assertFalse(
                Ec2MetadataType.isExampleHost("")
        );

        assertFalse(
                Ec2MetadataType.isExampleHost("not-a-url")
        );
    }

    @Test
    void nullUrlThrowsException() {

        assertThrows(
                NullPointerException.class,
                () -> Ec2MetadataType.isExampleHost(null)
        );
    }

    @Test
    void malformedUrlThrowsException() {

        assertThrows(
                IllegalArgumentException.class,
                () -> Ec2MetadataType.isExampleHost(
                        "http://[invalid"
                )
        );
    }
}