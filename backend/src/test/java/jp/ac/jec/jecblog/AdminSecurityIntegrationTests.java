package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import jp.ac.jec.jecblog.config.JwtConfig;
import jp.ac.jec.jecblog.entity.User;
import jp.ac.jec.jecblog.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminSecurityIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder passwords;
    @Autowired JwtEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    User user;
    String token;
    private final String password = UUID.randomUUID().toString();

    @BeforeEach void prepare() throws Exception {
        user = users.saveAndFlush(new User(UUID.randomUUID() + "@example.test", passwords.encode(password), "Admin test"));
        token = login();
    }
    @AfterEach void clean() {
        jdbc.update("delete from dbo.jecblog_users where id = ?", user.getId());
    }
    String login() throws Exception {
        var response = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", user.getEmail(), "password", password))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.passwordHash").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        return mapper.readTree(response).get("accessToken").asText();
    }
    void role(String role) { jdbc.update("update dbo.jecblog_users set role = ? where id = ?", role, user.getId()); }
    String signed(String role, Instant issued, Instant expiry, String email, String subject) {
        var claims = JwtClaimsSet.builder().issuer(JwtConfig.ISSUER).subject(subject).claim("email", email)
                .claim("role", role).issuedAt(issued).expiresAt(expiry).build();
        return encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
    @Test void guestIs401AndUserIs403AcrossAdminPrefix() throws Exception {
        for (String path : new String[]{"/api/admin/dashboard", "/api/admin/future/users", "/api/admin"}) {
            mvc.perform(get(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
            mvc.perform(get(path).header("Authorization", "Bearer " + token))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        }
    }
    @Test void adminLoginHasAdminRoleAndCanAccessProbeAndProfile() throws Exception {
        role("ADMIN"); String admin = login();
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.passwordHash").doesNotExist());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }
    @Test void publicRegistrationCannotChooseAdmin() throws Exception {
        String email = UUID.randomUUID() + "@example.test";
        try {
            mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of("email", email, "password", password, "displayName", "Test", "role", "ADMIN"))))
                    .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("USER"));
            assertThat(users.findByEmail(email).orElseThrow().getRole().name()).isEqualTo("USER");
        } finally { users.findByEmail(email).ifPresent(users::delete); }
    }
    @Test void profileCannotChooseAdmin() throws Exception {
        mvc.perform(put("/api/users/me").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("displayName", "Changed", "role", "ADMIN"))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.role").value("USER"));
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
    }
    @Test void promotionInvalidatesOldUserTokenUntilLogin() throws Exception {
        role("ADMIN");
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + login())).andExpect(status().isOk());
    }
    @Test void demotionImmediatelyInvalidatesOldAdminToken() throws Exception {
        role("ADMIN"); String admin = login(); role("USER");
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + admin)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + login())).andExpect(status().isForbidden());
    }
    @Test void signedAdminClaimDoesNotOverrideDatabaseUserRole() throws Exception {
        String forged = signed("ADMIN", Instant.now(), Instant.now().plusSeconds(600), user.getEmail(), user.getId().toString());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + forged)).andExpect(status().isUnauthorized());
    }
    @Test void tamperedPayloadIsRejected() throws Exception {
        String[] pieces = token.split("\\.");
        String payload = new String(java.util.Base64.getUrlDecoder().decode(pieces[1]), java.nio.charset.StandardCharsets.UTF_8)
                .replace("USER", "ADMIN");
        String tampered = pieces[0] + "." + java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8)) + "." + pieces[2];
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + tampered)).andExpect(status().isUnauthorized());
    }
    @Test void expiredAdminTokenIsRejected() throws Exception {
        role("ADMIN");
        String expired = signed("ADMIN", Instant.now().minusSeconds(600), Instant.now().minusSeconds(60), user.getEmail(), user.getId().toString());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + expired)).andExpect(status().isUnauthorized());
    }
    @Test void deletedAccountCannotUseOldAdminToken() throws Exception {
        role("ADMIN"); String admin = login(); users.deleteById(user.getId());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + admin)).andExpect(status().isUnauthorized());
    }
    @Test void identityClaimsMustMatchExistingUser() throws Exception {
        role("ADMIN");
        String mismatch = signed("ADMIN", Instant.now(), Instant.now().plusSeconds(600), "different@example.test", user.getId().toString());
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + mismatch)).andExpect(status().isUnauthorized());
    }
    @Test void adminRetainsCreationButDoesNotBypassArticleOwnership() throws Exception {
        role("ADMIN"); String admin = login();
        User other = users.saveAndFlush(new User(UUID.randomUUID() + "@example.test", passwords.encode(password), "Other"));
        Long ownArticleId = null;
        Long otherArticleId = null;
        try {
            String request = mapper.writeValueAsString(Map.of("title", "Admin article", "content", "Body", "status", "DRAFT"));
            String created = mvc.perform(post("/api/articles").header("Authorization", "Bearer " + admin)
                    .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            ownArticleId = mapper.readTree(created).get("id").asLong();
            String otherToken = signed("USER", Instant.now(), Instant.now().plusSeconds(600), other.getEmail(), other.getId().toString());
            String otherCreated = mvc.perform(post("/api/articles").header("Authorization", "Bearer " + otherToken)
                    .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            otherArticleId = mapper.readTree(otherCreated).get("id").asLong();
            mvc.perform(put("/api/articles/" + otherArticleId).header("Authorization", "Bearer " + admin)
                    .contentType(MediaType.APPLICATION_JSON).content(request)).andExpect(status().isForbidden());
            mvc.perform(delete("/api/articles/" + otherArticleId).header("Authorization", "Bearer " + admin))
                    .andExpect(status().isForbidden());
            mvc.perform(get("/api/articles/" + otherArticleId).header("Authorization", "Bearer " + admin))
                    .andExpect(status().isNotFound());
        } finally {
            if (ownArticleId != null) jdbc.update("delete from dbo.jecblog_articles where id = ?", ownArticleId);
            if (otherArticleId != null) jdbc.update("delete from dbo.jecblog_articles where id = ?", otherArticleId);
            users.deleteById(other.getId());
        }
    }
    @Test void ordinaryUserCanStillCreateTag() throws Exception {
        var result = mvc.perform(post("/api/tags").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("name", "admin-regression-" + UUID.randomUUID()))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        jdbc.update("delete from dbo.jecblog_tags where id = ?", mapper.readTree(result).get("id").asLong());
    }
}
