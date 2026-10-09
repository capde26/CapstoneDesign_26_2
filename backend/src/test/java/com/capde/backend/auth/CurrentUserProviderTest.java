package com.capde.backend.auth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CurrentUserProviderTest {

    private final CurrentUserProvider currentUserProvider =
            new CurrentUserProvider();

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void getCurrentUserIdReturnsJwtSubject() {
        Jwt jwt = new Jwt(
                "test-token",
                Instant.now(),
                Instant.now().plusSeconds(300),
                Map.of("alg", "RS256"),
                Map.of("sub", "user-123")
        );

        Authentication authentication = mock(Authentication.class);

        when(authentication.getPrincipal()).thenReturn(jwt);

        SecurityContextHolder.getContext()
                .setAuthentication(authentication);

        String result = currentUserProvider.getCurrentUserId();

        assertEquals("user-123", result);
    }
}