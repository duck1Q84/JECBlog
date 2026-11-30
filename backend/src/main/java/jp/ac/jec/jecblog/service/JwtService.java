package jp.ac.jec.jecblog.service;

import java.time.Instant;
import jp.ac.jec.jecblog.config.JwtConfig;
import jp.ac.jec.jecblog.entity.User;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
    private final JwtEncoder encoder;
    private final long expirationSeconds;

    public JwtService(JwtEncoder encoder, @Value("${app.jwt.expiration-seconds}") long expirationSeconds) {
        if (expirationSeconds < 60 || expirationSeconds > 86400) {
            throw new IllegalArgumentException("JWT expiration must be between 60 and 86400 seconds");
        }
        this.encoder = encoder;
        this.expirationSeconds = expirationSeconds;
    }

    public String issue(User user) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder()
                .issuer(JwtConfig.ISSUER)
                .subject(user.getId().toString())
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name())
                .claim("authVersion", user.getAuthVersion())
                .issuedAt(now)
                .expiresAt(now.plusSeconds(expirationSeconds))
                .build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
                .getTokenValue();
    }
}
