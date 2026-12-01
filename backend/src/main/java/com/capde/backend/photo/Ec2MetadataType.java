
package com.capde.backend.photo;

import java.net.URI;
import java.util.Arrays;
import java.util.Optional;

public enum Ec2MetadataType {

    INSTANCE_ID("instance-id"),
    INSTANCE_TYPE("instance-type"),
    AMI_ID("ami-id");

    private static final String IMDS_HOST = "169.254.169.254";
    private static final String METADATA_PREFIX = "/latest/meta-data/";

    private final String path;

    Ec2MetadataType(String path) {
        this.path = path;
    }

    public String getPath() {
        return METADATA_PREFIX + path;
    }

    public String getTypeName() {
        return path;
    }

    public static Optional<Ec2MetadataType> fromImageUrl(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            return Optional.empty();
        }

        try {
            URI uri = URI.create(imageUrl);

            if (!"http".equalsIgnoreCase(uri.getScheme())
                    || !IMDS_HOST.equals(uri.getHost())
                    || uri.getPort() != -1
                    || uri.getRawUserInfo() != null
                    || uri.getRawQuery() != null
                    || uri.getRawFragment() != null) {
                return Optional.empty();
            }

            return Arrays.stream(values())
                    .filter(type -> type.getPath().equals(uri.getRawPath()))
                    .findFirst();

        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
    }
}
