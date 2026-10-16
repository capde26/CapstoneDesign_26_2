
package com.capde.backend.auth;

import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserResponse;

@Service
public class CognitoUserService {

    private final CognitoIdentityProviderClient cognitoClient;

    public CognitoUserService(CognitoIdentityProviderClient cognitoClient) {
        this.cognitoClient = cognitoClient;
    }

    public String getUserName(String accessToken, String fallbackUserId) {

        GetUserResponse response = cognitoClient.getUser(
                GetUserRequest.builder()
                        .accessToken(accessToken)
                        .build());

        return response.userAttributes().stream()
                .filter(attribute -> "name".equals(attribute.name()))
                .map(AttributeType::value)
                .filter(value -> value != null && !value.isBlank())
                .findFirst()
                .orElse(fallbackUserId);
    }
}
