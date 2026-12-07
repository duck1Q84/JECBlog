package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.Duration;
import java.util.Map;
import jp.ac.jec.jecblog.config.JwtConfig;
import jp.ac.jec.jecblog.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.*;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.*;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(LoginIntegrationTests.ProtectedTestController.class)
class LoginIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository repository;
    @Autowired JwtDecoder decoder;
    @Autowired JwtEncoder encoder;
    private long userId;

    // Test-only endpoint: no additional production business API is introduced.
    @RestController
    static class ProtectedTestController {
        @RequestMapping(path = "/api/test/authenticated", method = {RequestMethod.GET, RequestMethod.POST})
        Map<String, Object> authenticated(Authentication authentication) {
            return Map.of("id", authentication.getName(), "authorities",
                    authentication.getAuthorities().stream().map(Object::toString).toList());
        }
    }

    @BeforeEach
    void createAccount() throws Exception {
        repository.deleteAll();
        String response = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"student@example.com\",\"password\":\"TestPass123!\",\"displayName\":\"Student\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        userId = mapper.readTree(response).get("id").asLong();
    }

    @Test
    void protectedTestEndpointReturnsAuthenticatedAfterLogin() throws Exception {
        mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + login()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(userId))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void protectedTestEndpointRejectsMissingToken() throws Exception {
        mvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void protectedTestEndpointRejectsInvalidToken() throws Exception {
        mvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    private String loginBody(String email, String password) throws Exception {
        return mapper.writeValueAsString(Map.of("email", email, "password", password));
    }

    private String login() throws Exception {
        var result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(" STUDENT@example.com ", "TestPass123!")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.id").value(userId))
                .andExpect(jsonPath("$.user.email").value("student@example.com"))
                .andExpect(jsonPath("$.user.displayName").value("Student"))
                .andExpect(jsonPath("$.user.role").value("USER"))
                .andExpect(jsonPath("$.user.password").doesNotExist())
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andExpect(header().string("Cache-Control", org.hamcrest.Matchers.containsString("no-store")))
                .andReturn();
        assertThat(result.getRequest().getSession(false)).isNull();
        return mapper.readTree(result.getResponse().getContentAsString()).get("accessToken").asText();
    }

    @Test
    void correctCredentialsIssueVerifiableJwtWithRequiredClaimsAndExpiry() throws Exception {
        Jwt jwt = decoder.decode(login());
        assertThat(jwt.getSubject()).isEqualTo(Long.toString(userId));
        assertThat(jwt.getClaimAsString("email")).isEqualTo("student@example.com");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("USER");
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(JwtConfig.ISSUER);
        assertThat(jwt.getHeaders().get("alg")).isEqualTo("HS256");
        assertThat(Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt())).isEqualTo(Duration.ofHours(1));
        assertThat(jwt.getClaims()).doesNotContainKeys("password", "passwordHash");
    }

    @Test
    void wrongPasswordAndUnknownEmailHaveIdenticalFailureResponses() throws Exception {
        var wrong = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("student@example.com", "WrongPassword!")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"))
                .andExpect(jsonPath("$.message").value("Invalid email or password"))
                .andExpect(jsonPath("$.accessToken").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        var unknown = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("missing@example.com", "TestPass123!")))
                .andExpect(status().isUnauthorized()).andReturn().getResponse().getContentAsString();
        assertThat(unknown).isEqualTo(wrong);
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void bearerTokenCreatesAuthenticationAndAuthoritiesWithoutSession() throws Exception {
        String token = login();
        mvc.perform(get("/api/test/authenticated").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(Long.toString(userId)))
                .andExpect(jsonPath("$.authorities[0]").value("ROLE_USER"));
        mvc.perform(post("/api/test/authenticated").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
        mvc.perform(get("/api/test/authenticated")).andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @Test
    void protectedEndpointRejectsMissingToken() throws Exception {
        mvc.perform(get("/api/test/authenticated")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/test/authenticated")).andExpect(status().isUnauthorized());
    }

    @Test
    void bearerTokensAreNotAcceptedInQueryParametersOrCookies() throws Exception {
        String token = login();
        mvc.perform(get("/api/test/authenticated").param("access_token", token))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/test/authenticated").cookie(new jakarta.servlet.http.Cookie("access_token", token)))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void tamperedSignatureIsRejected() throws Exception {
        String token = login();
        int signature = token.lastIndexOf('.') + 1;
        char replacement = token.charAt(signature) == 'A' ? 'B' : 'A';
        String tampered = token.substring(0, signature) + replacement + token.substring(signature + 1);
        assertThatThrownBy(() -> decoder.decode(tampered)).isInstanceOf(JwtException.class);
        mvc.perform(get("/api/test/authenticated").header(HttpHeaders.AUTHORIZATION, "Bearer " + tampered))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"expired", "wrong-issuer", "missing-expiry", "missing-role", "invalid-subject", "unknown-role"})
    void invalidSignedTokensAreRejected(String scenario) throws Exception {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().issuer(scenario.equals("wrong-issuer") ? "other" : JwtConfig.ISSUER)
                .subject(scenario.equals("invalid-subject") ? "not-a-user-id" : Long.toString(userId))
                .claim("email", "student@example.com").issuedAt(now.minusSeconds(600));
        if (!scenario.equals("missing-role")) {
            claims.claim("role", scenario.equals("unknown-role") ? "SUPERUSER" : "USER");
        }
        if (!scenario.equals("missing-expiry")) {
            claims.expiresAt(scenario.equals("expired") ? now.minusSeconds(60) : now.plusSeconds(600));
        }
        String token = encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims.build())).getTokenValue();
        assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
        mvc.perform(get("/api/test/authenticated").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"not-a-jwt", "eyJhbGciOiJub25lIn0.eyJzdWIiOiIxIn0."})
    void malformedAndUnsignedTokensAreRejected(String token) throws Exception {
        mvc.perform(get("/api/test/authenticated").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void validatesLoginInputBeforePasswordVerification() throws Exception {
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("invalid-email", "TestPass123!")))
                .andExpect(status().isBadRequest());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody("student@example.com", "密".repeat(25))))
                .andExpect(status().isBadRequest());
    }

    @Test
    void validTokenPassesSecurityForExistingRouteWithUnsupportedMethod() throws Exception {
        mvc.perform(get("/api/auth/register")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/auth/register").header(HttpHeaders.AUTHORIZATION, "Bearer " + login()))
                .andExpect(status().isMethodNotAllowed());
    }
}
