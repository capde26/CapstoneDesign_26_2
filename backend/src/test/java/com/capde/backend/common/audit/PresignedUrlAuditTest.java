package com.capde.backend.common.audit;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.capde.backend.common.exception.GlobalExceptionHandler;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import static org.assertj.core.api.Assertions.assertThat;

class PresignedUrlAuditTest {
    @Test
    void logsCorrelationHashWithoutRawKeyOrSensitiveInput() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(PresignedUrlAudit.class);
        ListAppender<ILoggingEvent> capture = new ListAppender<>();
        capture.start();
        logger.addAppender(capture);
        String hostileKey = "user/photo\r\nAuthorization: Bearer secret-token https://s3.example/a?X-Amz-Signature=secret";
        try {
            PresignedUrlAudit.issued(PresignedUrlAudit.Purpose.UPLOAD, hostileKey, Duration.ofMinutes(10));
            String expected = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(hostileKey.getBytes(StandardCharsets.UTF_8)));
            assertThat(capture.list).hasSize(1);
            assertThat(capture.list.getFirst().getFormattedMessage())
                    .contains("event=presigned_url_issued", "purpose=UPLOAD", "method=PUT",
                            "objectKeyHash=" + expected, "expiresSeconds=600")
                    .doesNotContain("secret", "Bearer", "https://", "\r", "\n", "user/photo");
        } finally {
            logger.detachAppender(capture);
            capture.stop();
        }
    }

    @Test
    void exceptionMessagesAndCausesCannotLeakIntoApplicationLog() {
        Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        ListAppender<ILoggingEvent> capture = new ListAppender<>();
        capture.start();
        logger.addAppender(capture);
        try {
            var response = new GlobalExceptionHandler().handleException(
                    new RuntimeException("Bearer secret https://s3.example?X-Amz-Signature=secret",
                            new IllegalStateException("AWS_SECRET_ACCESS_KEY=secret")));
            assertThat(response.getStatusCode().value()).isEqualTo(500);
            assertThat(capture.list).hasSize(1);
            assertThat(capture.list.getFirst().getFormattedMessage())
                    .contains("event=unhandled_exception type=java.lang.RuntimeException")
                    .doesNotContain("secret", "Bearer", "https://");
            assertThat(capture.list.getFirst().getThrowableProxy()).isNull();
        } finally {
            logger.detachAppender(capture);
            capture.stop();
        }
    }
}
