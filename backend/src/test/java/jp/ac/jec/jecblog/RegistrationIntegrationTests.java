package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.stream.Stream;
import jp.ac.jec.jecblog.entity.User;
import jp.ac.jec.jecblog.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RegistrationIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository repository;
    @Autowired PasswordEncoder encoder;

    @BeforeEach
    void clearTestUsers() {
        repository.deleteAll();
    }

    private String body(String email, String password, String displayName) throws Exception {
        return mapper.writeValueAsString(Map.of("email", email, "password", password, "displayName", displayName));
    }

    @Test
    void registersAnonymousUserAndPersistsOnlyHash() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body(" Student@Example.com ", "TestPass123!", " 学生 ")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.email").value("student@example.com"))
                .andExpect(jsonPath("$.displayName").value("学生"))
                .andExpect(jsonPath("$.role").value("USER"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
        User saved = repository.findAll().get(0);
        assertThat(saved.getPasswordHash()).isNotEqualTo("TestPass123!").startsWith("$2");
        assertThat(encoder.matches("TestPass123!", saved.getPasswordHash())).isTrue();
        assertThat(saved.getCreatedAt()).isEqualTo(saved.getUpdatedAt());
    }

    @Test
    void duplicateEmailIgnoresCaseAndDoesNotReplaceUser() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(body("student@example.com", "TestPass123!", "Original"))).andExpect(status().isCreated());
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("STUDENT@example.com", "OtherPass123!", "Replacement")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_EXISTS"))
                .andExpect(jsonPath("$.message").value("Email is already registered"));
        assertThat(repository.count()).isEqualTo(1);
        assertThat(repository.findAll().get(0).getDisplayName()).isEqualTo("Original");
    }

    static Stream<Arguments> invalidInputs() {
        return Stream.of(
                Arguments.of("", "TestPass123!", "Student", "email"),
                Arguments.of("not-an-email", "TestPass123!", "Student", "email"),
                Arguments.of("a".repeat(250) + "@example.com", "TestPass123!", "Student", "email"),
                Arguments.of("s@example.com", "", "Student", "password"),
                Arguments.of("s@example.com", "short", "Student", "password"),
                Arguments.of("s@example.com", " ".repeat(10), "Student", "password"),
                Arguments.of("s@example.com", "a".repeat(73), "Student", "password"),
                Arguments.of("s@example.com", "密".repeat(25), "Student", "password"),
                Arguments.of("s@example.com", "TestPass123!", "  ", "displayName"),
                Arguments.of("s@example.com", "TestPass123!", "a".repeat(101), "displayName"));
    }

    @ParameterizedTest
    @MethodSource("invalidInputs")
    void validatesFieldsBeforePersistence(String email, String password, String name, String invalidField) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body(email, password, name)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.fieldErrors." + invalidField).isNotEmpty())
                .andExpect(jsonPath("$.password").doesNotExist());
        assertThat(repository.count()).isZero();
    }

    @Test
    void rejectsMissingFields() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.email").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.password").isNotEmpty())
                .andExpect(jsonPath("$.fieldErrors.displayName").isNotEmpty());
        assertThat(repository.count()).isZero();
    }

    @Test
    void acceptsExactly72Utf8Bytes() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(body("boundary@example.com", "密".repeat(24), "Boundary")))
                .andExpect(status().isCreated());
        assertThat(encoder.matches("密".repeat(24), repository.findAll().get(0).getPasswordHash())).isTrue();
    }

    @Test
    void rejectsMalformedJsonWithoutLeakingContent() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"secret"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("secret"))));
    }

    @Test
    void ignoresClientSuppliedRoleAndHash() throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"role@example.com","password":"TestPass123!","displayName":"Student",
                                 "role":"ADMIN","passwordHash":"plaintext"}
                                """))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.role").value("USER"));
        assertThat(encoder.matches("TestPass123!", repository.findAll().get(0).getPasswordHash())).isTrue();
    }

    @Test
    void databaseEnforcesUniquenessEvenWithoutServicePrecheck() {
        repository.saveAndFlush(new User("unique@example.com", encoder.encode("TestPass123!"), "First"));
        assertThatThrownBy(() -> repository.saveAndFlush(
                new User("unique@example.com", encoder.encode("TestPass123!"), "Second")))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void otherEndpointsAreNotPublicAndFormLoginIsNotEnabled() throws Exception {
        mvc.perform(get("/api/users")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/login")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
    }
}
