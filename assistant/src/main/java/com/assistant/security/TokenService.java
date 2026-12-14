package com.assistant.security;

import com.assistant.config.JwtProperties;
import com.assistant.exception.ApiException;
import com.assistant.exception.ErrorCode;
import com.assistant.model.User;
import com.assistant.model.dto.auth.TokenResponse;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Issues and reads JWTs. Two kinds, told apart by the {@code token_type} claim:
 * short-lived access tokens for calling the API, and longer-lived refresh tokens
 * that can only be exchanged for a new pair at {@code /api/auth/refresh}.
 */
@Service
public class TokenService {

    public static final String TOKEN_TYPE_CLAIM = "token_type";
    public static final String ACCESS = "access";
    public static final String REFRESH = "refresh";

    private final JwtEncoder jwtEncoder;
    private final JwtDecoder refreshTokenDecoder;
    private final JwtProperties properties;

    public TokenService(JwtEncoder jwtEncoder, JwtProperties properties, SecurityTokenConfig config) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.refreshTokenDecoder = config.decoderFor(REFRESH);
    }

    public TokenResponse issueTokens(User user) {
        Instant now = Instant.now();
        String accessToken = encode(JwtClaimsSet.builder()
                .issuer(properties.getIssuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.getAccessTokenTtl()))
                .claim("email", user.getEmail())
                .claim(TOKEN_TYPE_CLAIM, ACCESS)
                .build());
        String refreshToken = encode(JwtClaimsSet.builder()
                .issuer(properties.getIssuer())
                .subject(user.getId().toString())
                .issuedAt(now)
                .expiresAt(now.plus(properties.getRefreshTokenTtl()))
                .id(UUID.randomUUID().toString())
                .claim(TOKEN_TYPE_CLAIM, REFRESH)
                .build());
        return new TokenResponse(accessToken, refreshToken, "Bearer", properties.getAccessTokenTtl().toSeconds());
    }

    /** Checks signature, expiry, issuer and type, and returns the user ID it was issued to. */
    public UUID readRefreshToken(String refreshToken) {
        try {
            Jwt jwt = refreshTokenDecoder.decode(refreshToken);
            return UUID.fromString(jwt.getSubject());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new ApiException(ErrorCode.INVALID_REFRESH_TOKEN);
        }
    }

    private String encode(JwtClaimsSet claims) {
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
