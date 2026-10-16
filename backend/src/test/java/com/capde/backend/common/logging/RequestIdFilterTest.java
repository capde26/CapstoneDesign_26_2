
package com.capde.backend.common.logging;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RequestIdFilterTest {

    private final RequestIdFilter filter = new RequestIdFilter();

    @Test
    void validRequestIdIsPreserved() throws Exception {
        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", "/api/photos/photo-1");
        MockHttpServletResponse response =
                new MockHttpServletResponse();

        request.addHeader("X-Request-Id", "request-123");

        FilterChain chain = (req, res) ->
                assertEquals("request-123", MDC.get("requestId"));

        filter.doFilter(request, response, chain);

        assertEquals("request-123",
                response.getHeader("X-Request-Id"));
        assertNull(MDC.get("requestId"));
    }

    @Test
    void missingRequestIdGeneratesUuid() throws Exception {
        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", "/api/photos/photo-1");
        MockHttpServletResponse response =
                new MockHttpServletResponse();

        AtomicReference<String> capturedId = new AtomicReference<>();

        FilterChain chain = (req, res) ->
                capturedId.set(MDC.get("requestId"));

        filter.doFilter(request, response, chain);

        String requestId = response.getHeader("X-Request-Id");

        assertNotNull(requestId);
        assertEquals(requestId, capturedId.get());
        assertEquals(
                java.util.UUID.fromString(requestId).toString(),
                requestId);
        assertNull(MDC.get("requestId"));
    }

    @Test
    void invalidRequestIdIsReplaced() throws Exception {
        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", "/api/photos/photo-1");
        MockHttpServletResponse response =
                new MockHttpServletResponse();

        request.addHeader("X-Request-Id", "invalid id!");

        FilterChain chain = (req, res) ->
                assertNotEquals("invalid id!", MDC.get("requestId"));

        filter.doFilter(request, response, chain);

        String requestId = response.getHeader("X-Request-Id");

        assertNotNull(requestId);
        assertNotEquals("invalid id!", requestId);
        assertEquals(
                java.util.UUID.fromString(requestId).toString(),
                requestId);
        assertNull(MDC.get("requestId"));
    }

    @Test
    void mdcIsClearedEvenWhenRequestFails() {
        MockHttpServletRequest request =
                new MockHttpServletRequest("GET", "/api/photos/photo-1");
        MockHttpServletResponse response =
                new MockHttpServletResponse();

        FilterChain chain = (req, res) -> {
            assertNotNull(MDC.get("requestId"));
            throw new ServletException("test error");
        };

        assertThrows(ServletException.class,
                () -> filter.doFilter(request, response, chain));

        assertNull(MDC.get("requestId"));
    }
}
