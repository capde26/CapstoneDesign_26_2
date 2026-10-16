
package com.capde.backend.photo;

import com.capde.backend.common.logging.AccessDecisionLogger;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;

import org.slf4j.LoggerFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

@SpringBootTest(properties = {
        "spring.security.oauth2.resourceserver.jwt.issuer-uri=test-issuer",
        "cognito.client-id=test-client-id",
        "AWS_REGION=ap-northeast-2",
        "S3_BUCKET_NAME=test-bucket",
        "DYNAMODB_FOLDERS_TABLE_NAME=test-folders",
        "DYNAMODB_PHOTOS_TABLE_NAME=test-photos"
})
@AutoConfigureMockMvc
class PhotoAnonymousAccessTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    @Test
    void anonymousCannotViewPhotoList() throws Exception {
        mockMvc.perform(get("/api/folders/user-1/photos"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousCannotViewPhotoDetail() throws Exception {
        mockMvc.perform(get("/api/photos/photo-1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousCannotGetDownloadUrl() throws Exception {
        mockMvc.perform(get("/api/photos/photo-1/download-url"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousCannotChangeVisibility() throws Exception {
        mockMvc.perform(patch("/api/photos/photo-1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"visibility\":\"MEMBERS\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousCannotDeletePhoto() throws Exception {
        mockMvc.perform(delete("/api/photos/photo-1"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void anonymousAccessLogContainsRequestId() throws Exception {
        Logger logger = (Logger) LoggerFactory.getLogger(
                AccessDecisionLogger.class);

        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            mockMvc.perform(get("/api/photos/photo-1")
                    .header("X-Request-Id", "request-123"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(header().string(
                            "X-Request-Id", "request-123"));

            boolean logFound = appender.list.stream()
                    .map(ILoggingEvent::getFormattedMessage)
                    .anyMatch(message -> message.contains("requestId=request-123")
                            && message.contains("decision=DENY")
                            && message.contains("reason=UNAUTHENTICATED"));

            assertTrue(logFound,
                    "요청 ID가 포함된 익명 접근 차단 로그가 있어야 합니다.");

        } finally {
            logger.detachAppender(appender);
            appender.stop();
        }
    }

}
