
package com.capde.backend.auth;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;

@Component
public class CurrentUserProvider {

    public String getCurrentUserId() {
        return getCurrentJwt().getSubject();
    }

    public String getCurrentAccessToken() {
        return getCurrentJwt().getTokenValue();
    }

    private Jwt getCurrentJwt() {
        Authentication authentication =
                SecurityContextHolder.getContext().getAuthentication();

        return (Jwt) authentication.getPrincipal();
    }
}
