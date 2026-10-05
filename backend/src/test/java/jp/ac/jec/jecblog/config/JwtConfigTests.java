package jp.ac.jec.jecblog.config;

import java.security.SecureRandom;
import java.util.Base64;
import jp.ac.jec.jecblog.config.JwtConfig;
import jp.ac.jec.jecblog.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.JwtEncoder;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

class JwtConfigTests {
    @Test
    void rejectsEmptyShortAndInvalidBase64Secrets() {
        var config = new JwtConfig();
        assertThatThrownBy(() -> config.jwtSecretKey("")).isInstanceOf(IllegalArgumentException.class);
        String shortKey = Base64.getEncoder().encodeToString(new byte[16]);
        assertThatThrownBy(() -> config.jwtSecretKey(shortKey)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> config.jwtSecretKey("not base64!"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("JWT_SECRET must be Base64-encoded random bytes");
    }

    @Test
    void acceptsRandom256BitSecret() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        assertThat(new JwtConfig().jwtSecretKey(Base64.getEncoder().encodeToString(bytes)).getEncoded())
                .isEqualTo(bytes);
    }

    @Test
    void rejectsUnreasonableTokenLifetimes() {
        assertThatThrownBy(() -> new JwtService(mock(JwtEncoder.class), 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new JwtService(mock(JwtEncoder.class), 86401)).isInstanceOf(IllegalArgumentException.class);
    }
}
