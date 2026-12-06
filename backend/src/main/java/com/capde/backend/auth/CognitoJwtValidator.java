package com.capde.backend.auth;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

public class CognitoJwtValidator implements OAuth2TokenValidator<Jwt> {

    private final String clientId;

    public CognitoJwtValidator(String clientId) {
        this.clientId = clientId;
    }

    @Override
    public OAuth2TokenValidatorResult validate(Jwt jwt) {

        String tokenClientId = jwt.getClaimAsString("client_id");

        if (!clientId.equals(tokenClientId)) {
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token")
            );
        }

        String tokenUse = jwt.getClaimAsString("token_use");

        if (!"access".equals(tokenUse)) {
            return OAuth2TokenValidatorResult.failure(
                    new OAuth2Error("invalid_token")
            );
        }

        return OAuth2TokenValidatorResult.success();
    }
}