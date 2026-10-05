package jp.ac.jec.jecblog;
import com.fasterxml.jackson.databind.*;
import java.util.*;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ProfileIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired ArticleRepository articles;
    @Autowired PasswordEncoder encoder;
    User alice, bob;
    String token;
    @BeforeEach void prepare() throws Exception {
        clean();
        alice = users.saveAndFlush(new User("profile@example.com", encoder.encode("TestPass123!"), "Alice"));
        bob = users.saveAndFlush(new User("bob-profile@example.com", encoder.encode("TestPass123!"), "Bob"));
        token = mapper.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of("email", alice.getEmail(), "password", "TestPass123!"))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }
    @AfterEach void clean() { articles.deleteAll(); users.deleteAll(); }

    @Test void allMeEndpointsRequireAuthentication() throws Exception {
        mvc.perform(get("/api/users/me")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me/articles")).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/users/me").contentType(MediaType.APPLICATION_JSON).content("{}"))
            .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
    }
    @Test void returnsOnlyCurrentUserAndNeverPasswordHash() throws Exception {
        mvc.perform(get("/api/users/me").param("userId", bob.getId().toString()).header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.id").value(alice.getId()))
            .andExpect(jsonPath("$.email").value(alice.getEmail())).andExpect(jsonPath("$.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.createdAt").isNotEmpty()).andExpect(jsonPath("$.updatedAt").isNotEmpty());
    }
    @Test void updatesAllowedFieldsButIgnoresIdentityEmailPasswordAndRole() throws Exception {
        var body = new LinkedHashMap<String,Object>();
        body.put("displayName", "  Updated  "); body.put("bio", "技術ブログ");
        body.put("avatarUrl", "https://example.com/avatar.png");
        body.put("id", bob.getId()); body.put("userId", bob.getId()); body.put("email", bob.getEmail());
        body.put("role", "ADMIN"); body.put("passwordHash", "evil"); body.put("createdAt", "2000-01-01T00:00:00");
        User before = users.findById(alice.getId()).orElseThrow();
        mvc.perform(put("/api/users/me").param("userId", bob.getId().toString())
            .header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(body))).andExpect(status().isOk())
            .andExpect(jsonPath("$.displayName").value("Updated")).andExpect(jsonPath("$.bio").value("技術ブログ"))
            .andExpect(jsonPath("$.avatarUrl").value("https://example.com/avatar.png"))
            .andExpect(jsonPath("$.id").value(alice.getId())).andExpect(jsonPath("$.role").value("USER"))
            .andExpect(jsonPath("$.email").value(alice.getEmail())).andExpect(jsonPath("$.passwordHash").doesNotExist());
        User after = users.findById(alice.getId()).orElseThrow();
        assertThat(after.getPasswordHash()).isEqualTo(before.getPasswordHash());
        assertThat(after.getCreatedAt()).isEqualTo(before.getCreatedAt());
        assertThat(after.getUpdatedAt()).isAfterOrEqualTo(before.getUpdatedAt());
        assertThat(users.findById(bob.getId()).orElseThrow().getDisplayName()).isEqualTo("Bob");
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token))
            .andExpect(jsonPath("$.displayName").value("Updated"));
    }
    @Test void invalidProfileIsRejectedWithoutChangingUser() throws Exception {
        for (var body : List.of(Map.of("displayName", " "),
                Map.of("displayName", "x".repeat(101)),
                Map.of("displayName", "Valid", "bio", "x".repeat(1001)),
                Map.of("displayName", "Valid", "avatarUrl", "https://example.com/" + "a".repeat(500)),
                Map.of("displayName", "Valid", "avatarUrl", "javascript:alert(1)"),
                Map.of("displayName", "Valid", "avatarUrl", "https://user:pass@example.com/a"),
                Map.of("displayName", "Valid", "avatarUrl", "/relative"))) {
            mvc.perform(put("/api/users/me").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)))
                .andExpect(status().isBadRequest());
        }
        assertThat(users.findById(alice.getId()).orElseThrow().getDisplayName()).isEqualTo("Alice");
    }
    @Test void optionalFieldsCanBeCleared() throws Exception {
        mvc.perform(put("/api/users/me").header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"Alice\",\"bio\":null,\"avatarUrl\":\"   \"}"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.bio").doesNotExist()).andExpect(jsonPath("$.avatarUrl").doesNotExist());
    }
    @Test void ownArticlesIncludeBothStatusesExcludeOtherUsersAndPaginate() throws Exception {
        long published = articles.saveAndFlush(new Article("Public", "body", ArticleStatus.PUBLISHED, alice)).getId();
        long draft = articles.saveAndFlush(new Article("Draft", "body", ArticleStatus.DRAFT, alice)).getId();
        articles.saveAndFlush(new Article("Bob public", "body", ArticleStatus.PUBLISHED, bob));
        articles.saveAndFlush(new Article("Bob draft", "body", ArticleStatus.DRAFT, bob));
        mvc.perform(get("/api/users/me/articles").param("userId", bob.getId().toString())
            .header("Authorization", "Bearer " + token)).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2)).andExpect(jsonPath("$.content", hasSize(2)))
            .andExpect(jsonPath("$.content[0].id").value(draft)).andExpect(jsonPath("$.content[1].id").value(published));
        mvc.perform(get("/api/users/me/articles").param("page", "1").param("size", "1")
            .header("Authorization", "Bearer " + token)).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(published)).andExpect(jsonPath("$.totalPages").value(2));
        mvc.perform(get("/api/users/me/articles").param("page", "9").header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(0)));
        mvc.perform(get("/api/users/me/articles").param("size", "101").header("Authorization", "Bearer " + token))
            .andExpect(status().isBadRequest());
    }
    @Test void tokenForDeletedUserIsRejected() throws Exception {
        users.deleteById(alice.getId());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/users/me/articles").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
        mvc.perform(put("/api/users/me").header("Authorization", "Bearer " + token)
            .contentType(MediaType.APPLICATION_JSON).content("{\"displayName\":\"Alice\"}")).andExpect(status().isUnauthorized());
    }
}
