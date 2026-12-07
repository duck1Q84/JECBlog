package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDateTime;
import java.util.*;
import java.util.regex.Pattern;
import jp.ac.jec.jecblog.entity.User;
import jp.ac.jec.jecblog.repository.*;
import jp.ac.jec.jecblog.service.PasswordResetService;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {"spring.mail.host=smtp.invalid", "app.mail.from=noreply@jecblog.test",
        "app.frontend-base-url=http://app.test/"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PasswordResetIntegrationTests {
    static final Pattern LINK = Pattern.compile("http://app\\.test/password/reset\\?token=([A-Za-z0-9_-]{43})\n");
    static final String OLD = "OldPass123!", NEW = "NewPass456!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired PasswordResetTokenRepository tokens;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean JavaMailSender mail;
    User alice;

    @BeforeEach void prepare() {
        clean();
        alice = users.saveAndFlush(new User("reset@example.com", encoder.encode(OLD), "アリス"));
    }

    @AfterEach void clean() { tokens.deleteAll(); users.deleteAll(); }

    ResultActions post(String path, Map<String, ?> body) throws Exception {
        return mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post(path)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(body)));
    }

    ResultActions requestReset(String email) throws Exception {
        return post("/api/auth/password-reset/request", Map.of("email", email));
    }

    /** Requests a reset and returns the token from the email sent for it. */
    String emailedToken(int expectedMails) throws Exception {
        requestReset(alice.getEmail()).andExpect(status().isAccepted()).andExpect(content().string(""));
        var captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, timeout(5000).times(expectedMails)).send(captor.capture());
        var matcher = LINK.matcher(captor.getValue().getText());
        assertThat(matcher.find()).isTrue();
        return matcher.group(1);
    }

    ResultActions confirm(String token, String password) throws Exception {
        return post("/api/auth/password-reset/confirm", Map.of("token", token, "password", password));
    }

    ResultActions login(String password) throws Exception {
        return post("/api/auth/login", Map.of("email", alice.getEmail(), "password", password));
    }

    @Test void emailsAOneTimeLinkThatChangesThePasswordAndRevokesExistingSessions() throws Exception {
        String jwt = mapper.readTree(login(OLD).andExpect(status().isOk()).andReturn().getResponse()
                .getContentAsString()).get("accessToken").asText();
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + jwt)).andExpect(status().isOk());

        // Case and surrounding spaces in the email are normalised like login.
        requestReset("  RESET@Example.com ").andExpect(status().isAccepted());
        var captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail, timeout(5000)).send(captor.capture());
        SimpleMailMessage message = captor.getValue();
        assertThat(message.getTo()).containsExactly("reset@example.com");
        assertThat(message.getFrom()).isEqualTo("noreply@jecblog.test");
        assertThat(message.getSubject()).isEqualTo("【JECBlog】パスワード再設定のご案内");
        assertThat(message.getText()).startsWith("アリス 様").contains("日本時間").contains("1回のみ有効");
        var matcher = LINK.matcher(message.getText());
        assertThat(matcher.find()).isTrue();
        String token = matcher.group(1);
        // Only a SHA-256 hash is stored, never the emailed token.
        assertThat(tokens.findAll()).singleElement().satisfies(t -> {
            assertThat(t.getTokenHash()).hasSize(64).doesNotContain(token);
            assertThat(t.getExpiresAt()).isBetween(LocalDateTime.now(java.time.ZoneOffset.UTC).plusMinutes(29),
                    LocalDateTime.now(java.time.ZoneOffset.UTC).plusMinutes(31));
        });

        post("/api/auth/password-reset/verify", Map.of("token", token)).andExpect(status().isNoContent());
        confirm(token, NEW).andExpect(status().isNoContent()).andExpect(content().string(""));

        login(OLD).andExpect(status().isUnauthorized());
        login(NEW).andExpect(status().isOk());
        mvc.perform(get("/api/users/me").header("Authorization", "Bearer " + jwt)).andExpect(status().isUnauthorized());
        // One use only.
        confirm(token, "Another789!").andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RESET_TOKEN_INVALID"));
        post("/api/auth/password-reset/verify", Map.of("token", token)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("RESET_TOKEN_INVALID"));
        login(NEW).andExpect(status().isOk());
    }

    @Test void unknownDisabledAndMalformedEmailsRevealNothingAndSendNothing() throws Exception {
        requestReset("nobody@example.com").andExpect(status().isAccepted()).andExpect(content().string(""));
        alice.changeEnabled(false);
        users.saveAndFlush(alice);
        requestReset(alice.getEmail()).andExpect(status().isAccepted()).andExpect(content().string(""));
        for (String bad : List.of("", "not-an-email", "a@" + "b".repeat(260) + ".com")) {
            requestReset(bad).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        post("/api/auth/password-reset/request", Map.of()).andExpect(status().isBadRequest());
        verify(mail, after(500).never()).send(any(SimpleMailMessage.class));
        assertThat(tokens.count()).isZero();
    }

    @Test void newerRequestReplacesOlderLink() throws Exception {
        String first = emailedToken(1);
        String second = emailedToken(2);
        assertThat(second).isNotEqualTo(first);
        confirm(first, NEW).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RESET_TOKEN_INVALID"));
        login(OLD).andExpect(status().isOk());
        confirm(second, NEW).andExpect(status().isNoContent());
        login(NEW).andExpect(status().isOk());
    }

    @Test void expiredLinkIsRejected() throws Exception {
        String token = emailedToken(1);
        jdbc.update("update dbo.jecblog_password_reset_tokens set expires_at = ?",
                LocalDateTime.now(java.time.ZoneOffset.UTC).minusSeconds(1));
        post("/api/auth/password-reset/verify", Map.of("token", token)).andExpect(status().isBadRequest());
        confirm(token, NEW).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RESET_TOKEN_INVALID"));
        login(OLD).andExpect(status().isOk());
    }

    @Test void accountDisabledAfterRequestCannotReset() throws Exception {
        String token = emailedToken(1);
        alice = users.findById(alice.getId()).orElseThrow();
        alice.changeEnabled(false);
        users.saveAndFlush(alice);
        post("/api/auth/password-reset/verify", Map.of("token", token)).andExpect(status().isBadRequest());
        confirm(token, NEW).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("RESET_TOKEN_INVALID"));
        assertThat(encoder.matches(OLD, users.findById(alice.getId()).orElseThrow().getPasswordHash())).isTrue();
    }

    @Test void invalidTokensAndPasswordsAreRejectedWithoutConsumingTheLink() throws Exception {
        String token = emailedToken(1);
        for (String bad : List.of("x", "A".repeat(43), token + "A", token.substring(1) + "!", "")) {
            confirm(bad, NEW).andExpect(status().isBadRequest());
        }
        for (String weak : List.of("short", " ".repeat(8), "あ".repeat(25), "x".repeat(73))) {
            confirm(token, weak).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        login(OLD).andExpect(status().isOk());
        confirm(token, NEW).andExpect(status().isNoContent());
    }

    @Test void concurrentSubmissionsOfOneLinkSucceedOnlyOnce() throws Exception {
        String token = emailedToken(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        try {
            var results = new ArrayList<java.util.concurrent.Future<Integer>>();
            for (String password : List.of("ParallelA111!", "ParallelB222!")) {
                results.add(pool.submit(() -> {
                    start.await();
                    return confirm(token, password).andReturn().getResponse().getStatus();
                }));
            }
            start.countDown();
            var statuses = new ArrayList<Integer>();
            for (var result : results) statuses.add(result.get(30, java.util.concurrent.TimeUnit.SECONDS));
            assertThat(statuses).containsExactlyInAnyOrder(204, 400);
        } finally {
            pool.shutdownNow();
        }
        assertThat(users.findById(alice.getId()).orElseThrow().getAuthVersion()).isEqualTo(1);
    }

    @Test void limitsEmailsPerAccountPerHourButStillAnswers202() throws Exception {
        for (int i = 1; i <= PasswordResetService.HOURLY_LIMIT; i++) emailedToken(i);
        requestReset(alice.getEmail()).andExpect(status().isAccepted());
        verify(mail, after(500).times(PasswordResetService.HOURLY_LIMIT)).send(any(SimpleMailMessage.class));
        assertThat(tokens.count()).isEqualTo(PasswordResetService.HOURLY_LIMIT);
    }

    @Test void smtpFailureDoesNotChangeTheResponse() throws Exception {
        doThrow(new MailSendException("smtp down")).when(mail).send(any(SimpleMailMessage.class));
        requestReset(alice.getEmail()).andExpect(status().isAccepted());
        verify(mail, timeout(5000)).send(any(SimpleMailMessage.class));
    }
}
