
package com.capde.backend.photo;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class Ec2MetadataTypeTest {

    private static final String IMDS_URL =
            "http://169.254.169.254/latest/meta-data/";

    @Test
    void acceptsThreeAllowedMetadataTypes() {

        assertEquals(
                Ec2MetadataType.INSTANCE_ID,
                Ec2MetadataType.fromImageUrl(
                        IMDS_URL + "instance-id"
                ).orElseThrow()
        );

        assertEquals(
                Ec2MetadataType.INSTANCE_TYPE,
                Ec2MetadataType.fromImageUrl(
                        IMDS_URL + "instance-type"
                ).orElseThrow()
        );

        assertEquals(
                Ec2MetadataType.AMI_ID,
                Ec2MetadataType.fromImageUrl(
                        IMDS_URL + "ami-id"
                ).orElseThrow()
        );
    }

    @Test
    void rejectsUnlistedMetadataPaths() {

        String[] invalidUrls = {
                IMDS_URL + "unlisted-path",
                IMDS_URL + "instance-id/extra",
                IMDS_URL + "instance-id/",
                IMDS_URL
        };

        for (String url : invalidUrls) {
            assertTrue(
                    Ec2MetadataType.fromImageUrl(url).isEmpty(),
                    "거부해야 하는 URL: " + url
            );
        }
    }

    @Test
    void rejectsInvalidHostsAndSchemes() {

        String[] invalidUrls = {
                "https://169.254.169.254/latest/meta-data/instance-id",
                "http://127.0.0.1/latest/meta-data/instance-id",
                "http://localhost/latest/meta-data/instance-id",
                "http://169.254.169.254:8080/latest/meta-data/instance-id",
                "file:///etc/passwd"
        };

        for (String url : invalidUrls) {
            assertTrue(
                    Ec2MetadataType.fromImageUrl(url).isEmpty(),
                    "거부해야 하는 URL: " + url
            );
        }
    }

    @Test
    void rejectsExtraUrlComponents() {

        String[] invalidUrls = {
                IMDS_URL + "instance-id?test=1",
                IMDS_URL + "instance-id#fragment",
                "http://user@169.254.169.254/latest/meta-data/instance-id"
        };

        for (String url : invalidUrls) {
            assertTrue(
                    Ec2MetadataType.fromImageUrl(url).isEmpty(),
                    "거부해야 하는 URL: " + url
            );
        }
    }

    @Test
    void rejectsNullAndMalformedUrls() {

        assertTrue(
                Ec2MetadataType.fromImageUrl(null).isEmpty()
        );

        assertTrue(
                Ec2MetadataType.fromImageUrl("").isEmpty()
        );

        assertTrue(
                Ec2MetadataType.fromImageUrl("not-a-url").isEmpty()
        );
    }
}
