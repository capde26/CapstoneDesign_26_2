
package com.capde.backend.common.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import static org.junit.jupiter.api.Assertions.*;

class AccessDecisionLoggerTest {

    @Test
    void accessDecisionLogContainsRequiredFields() {
        Logger logger = (Logger) LoggerFactory.getLogger(
                AccessDecisionLogger.class);

        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();

        Level originalLevel = logger.getLevel();
        logger.setLevel(Level.INFO);
        logger.addAppender(appender);

        try {
            MDC.put("requestId", "request-123");

            AccessDecisionLogger accessDecisionLogger = new AccessDecisionLogger();

            accessDecisionLogger.log(
                    "user-1",
                    "photo-1",
                    "owner-1",
                    "PRIVATE",
                    "DENY",
                    "PRIVATE_NON_OWNER");

            assertEquals(1, appender.list.size());

            String message = appender.list.get(0)
                    .getFormattedMessage();

            assertEquals(
                    "accessDecision requestId=request-123 "
                            + "requesterId=user-1 "
                            + "photoId=photo-1 "
                            + "ownerId=owner-1 "
                            + "visibility=PRIVATE "
                            + "decision=DENY "
                            + "reason=PRIVATE_NON_OWNER",
                    message);

            assertFalse(message.contains("Bearer "));
            assertFalse(message.contains("X-Amz-Signature"));

        } finally {
            MDC.remove("requestId");
            logger.detachAppender(appender);
            logger.setLevel(originalLevel);
            appender.stop();
        }
    }

    @Test
    void unsafeLogValuesAreSanitized() {
        Logger logger = (Logger) LoggerFactory.getLogger(
                AccessDecisionLogger.class);

        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();

        Level originalLevel = logger.getLevel();
        logger.setLevel(Level.INFO);
        logger.addAppender(appender);

        try {
            MDC.put("requestId", "request-123");

            AccessDecisionLogger accessDecisionLogger = new AccessDecisionLogger();

            accessDecisionLogger.log(
                    "user-1",
                    "photo-1\r\nFORGED decision=ALLOW",
                    "x".repeat(200),
                    "PRIVATE",
                    "DENY",
                    "PRIVATE_NON_OWNER");

            assertEquals(1, appender.list.size());

            String message = appender.list.get(0)
                    .getFormattedMessage();

            // 줄바꿈으로 가짜 로그를 삽입할 수 없어야 함
            assertFalse(message.contains("\r"));
            assertFalse(message.contains("\n"));

            // 허용되지 않은 문자가 _로 변경되어야 함
            assertTrue(message.contains(
                    "photoId=photo-1__FORGED_decision_ALLOW"));

            // 로그 값은 최대 128자로 제한되어야 함
            assertTrue(message.contains(
                    "ownerId=" + "x".repeat(128) + " visibility="));

            assertFalse(message.contains("x".repeat(129)));

        } finally {
            MDC.remove("requestId");
            logger.detachAppender(appender);
            logger.setLevel(originalLevel);
            appender.stop();
        }
    }

}
