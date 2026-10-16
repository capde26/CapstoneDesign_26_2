
package com.capde.backend.auth;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

class CognitoUserServiceTest {

    private final CognitoIdentityProviderClient cognitoClient =
            mock(CognitoIdentityProviderClient.class);

    private final CognitoUserService cognitoUserService =
            new CognitoUserService(cognitoClient);

    @Test
    void returnsNameFromCognito() {
        GetUserResponse response = GetUserResponse.builder()
                .userAttributes(
                        AttributeType.builder()
                                .name("email")
                                .value("test@example.com")
                                .build(),
                        AttributeType.builder()
                                .name("name")
                                .value("홍길동")
                                .build())
                .build();

        when(cognitoClient.getUser(any(GetUserRequest.class)))
                .thenReturn(response);

        String name = cognitoUserService.getUserName(
                "test-access-token", "user-123");

        assertEquals("홍길동", name);

        ArgumentCaptor<GetUserRequest> captor =
                ArgumentCaptor.forClass(GetUserRequest.class);

        verify(cognitoClient).getUser(captor.capture());

        assertEquals(
                "test-access-token",
                captor.getValue().accessToken());
    }

    @Test
    void missingNameFallsBackToUserId() {
        GetUserResponse response = GetUserResponse.builder()
                .userAttributes(
                        AttributeType.builder()
                                .name("email")
                                .value("test@example.com")
                                .build())
                .build();

        when(cognitoClient.getUser(any(GetUserRequest.class)))
                .thenReturn(response);

        String name = cognitoUserService.getUserName(
                "test-access-token", "user-123");

        assertEquals("user-123", name);
    }

    @Test
    void blankNameFallsBackToUserId() {
        GetUserResponse response = GetUserResponse.builder()
                .userAttributes(
                        AttributeType.builder()
                                .name("name")
                                .value("")
                                .build())
                .build();

        when(cognitoClient.getUser(any(GetUserRequest.class)))
                .thenReturn(response);

        String name = cognitoUserService.getUserName(
                "test-access-token", "user-123");

        assertEquals("user-123", name);
    }
}
