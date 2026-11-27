
package com.capde.backend.photo;

import java.net.URI;
import java.util.Arrays;
import java.util.Optional;

public enum Ec2MetadataType {

    INSTANCE_ID("instance-id"),
    INSTANCE_TYPE("instance-type"),
    AMI_ID("ami-id");

    private static final String IMDS_HOST = "169.254.169.254";

    private final String path;

    Ec2MetadataType(String path) {
        this.path = path;
    }

    public String getPath() {
        return IMDS_HOST;
    }

    public String getTypeName() {
        return path;
    }

    public static boolean isExampleHost(String imageUrl) {
        
        URI uri = URI.create(imageUrl);

        boolean matches = IMDS_HOST.equalsIgnoreCase(uri.getHost());

        return matches;
    }
}
