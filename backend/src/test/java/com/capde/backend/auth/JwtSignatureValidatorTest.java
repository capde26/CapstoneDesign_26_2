package com.capde.backend.auth;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtSignatureValidatorTest {

    @Test
    void validSignaturePasses() throws Exception {
        KeyPair keyPair = generateRsaKeyPair();

        SignedJWT signedJwt = createSignedJwt(keyPair);

        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withPublicKey((RSAPublicKey) keyPair.getPublic())
                        .build();

        Jwt jwt = decoder.decode(signedJwt.serialize());

        assertEquals("user-123", jwt.getSubject());
    }

    @Test
    void tamperedSignatureFails() throws Exception {
        KeyPair signingKeyPair = generateRsaKeyPair();
        KeyPair differentKeyPair = generateRsaKeyPair();

        SignedJWT signedJwt = createSignedJwt(signingKeyPair);

        NimbusJwtDecoder decoder =
                NimbusJwtDecoder.withPublicKey(
                                (RSAPublicKey) differentKeyPair.getPublic()
                        )
                        .build();

        assertThrows(
                BadJwtException.class,
                () -> decoder.decode(signedJwt.serialize())
        );
    }

    private KeyPair generateRsaKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);

        return generator.generateKeyPair();
    }

    private SignedJWT createSignedJwt(KeyPair keyPair) throws Exception {
        Instant now = Instant.now();

        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject("user-123")
                .issueTime(Date.from(now))
                .expirationTime(Date.from(now.plusSeconds(300)))
                .build();

        SignedJWT signedJwt = new SignedJWT(
                new JWSHeader(JWSAlgorithm.RS256),
                claims
        );

        signedJwt.sign(
                new RSASSASigner(keyPair.getPrivate())
        );

        return signedJwt;
    }
}