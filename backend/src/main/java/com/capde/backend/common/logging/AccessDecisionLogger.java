package com.capde.backend.common.logging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

@Component
public class AccessDecisionLogger {

        private static final Logger log = LoggerFactory.getLogger(AccessDecisionLogger.class);

        private static final Pattern UNSAFE_LOG_CHARS = Pattern.compile("[^\\p{Alnum}._:@/#-]");

        private static final int MAX_LOG_VALUE_LENGTH = 128;

        public void log(
                        String requesterId,
                        String photoId,
                        String ownerId,
                        String visibility,
                        String decision,
                        String reason) {

                String requestId = MDC.get(RequestIdFilter.REQUEST_ID_KEY);

                log.info(
                                "accessDecision requestId={} requesterId={} photoId={} ownerId={} visibility={} decision={} reason={}",
                                safe(requestId),
                                safe(requesterId),
                                safe(photoId),
                                safe(ownerId),
                                safe(visibility),
                                safe(decision),
                                safe(reason));
        }

        private String safe(String value) {
                if (value == null || value.isBlank()) {
                        return "-";
                }

                String sanitized = UNSAFE_LOG_CHARS
                                .matcher(value)
                                .replaceAll("_");

                if (sanitized.length() > MAX_LOG_VALUE_LENGTH) {
                        return sanitized.substring(0, MAX_LOG_VALUE_LENGTH);
                }

                return sanitized;
        }
}