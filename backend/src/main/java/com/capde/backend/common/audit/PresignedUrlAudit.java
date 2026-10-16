package com.capde.backend.common.audit;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Records URL issuance, never a successful S3 transfer or the URL/token itself. */
public final class PresignedUrlAudit {
    private static final Logger LOG = LoggerFactory.getLogger(PresignedUrlAudit.class);

    public enum Purpose { UPLOAD, DETAIL, DOWNLOAD, THUMBNAIL }

    private PresignedUrlAudit() {}

    public static void issued(Purpose purpose, String objectKey, Duration validity) {
        LOG.info("event=presigned_url_issued purpose={} method={} objectKeyHash={} expiresSeconds={}",
                purpose, purpose == Purpose.UPLOAD ? "PUT" : "GET",
                hash(objectKey), validity.toSeconds());
    }

    private static String hash(String objectKey) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(objectKey.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }
}
