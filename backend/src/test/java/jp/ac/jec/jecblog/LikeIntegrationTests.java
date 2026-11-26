package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.*;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LikeIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ArticleRepository articles;
    @Autowired UserRepository users;
    @Autowired LikeRepository likes;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    User alice, bob;
    Article article;
    String aliceToken, bobToken;

    @BeforeEach
    void prepare() throws Exception {
        clean();
        alice = users.saveAndFlush(new User("like-alice@example.com", encoder.encode("TestPass123!"), "Alice"));
        bob = users.saveAndFlush(new User("like-bob@example.com", encoder.encode("TestPass123!"), "Bob"));
        aliceToken = login(alice);
        bobToken = login(bob);
        article = articles.saveAndFlush(new Article("Like test", "body", ArticleStatus.PUBLISHED, alice));
    }

    @AfterEach
    void clean() {
        likes.deleteAll();
        articles.deleteAll();
        users.deleteAll();
    }

    String login(User user) throws Exception {
        return mapper.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", user.getEmail(), "password", "TestPass123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }

    String url() { return "/api/articles/" + article.getId() + "/likes"; }

    void like(String token) throws Exception {
        mvc.perform(post(url()).header("Authorization", "Bearer " + token))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
    }

    @Test
    void loggedInUserLikesOnceAndDuplicateIsIdempotent() throws Exception {
        like(aliceToken);
        var original = likes.findById(new LikeId(alice.getId(), article.getId())).orElseThrow().getCreatedAt();
        assertThat(original).isNotNull();
        like(aliceToken);
        assertThat(likes.count()).isEqualTo(1);
        assertThat(likes.findById(new LikeId(alice.getId(), article.getId())).orElseThrow().getCreatedAt()).isEqualTo(original);
        mvc.perform(get(url() + "/count")).andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void twoUsersLikeAndUnlikeOnlyRemovesCurrentUsersRecord() throws Exception {
        like(aliceToken);
        like(bobToken);
        mvc.perform(get(url() + "/count")).andExpect(status().isOk()).andExpect(jsonPath("$.count").value(2));
        for (int i = 0; i < 2; i++) {
            mvc.perform(delete(url()).header("Authorization", "Bearer " + aliceToken))
                    .andExpect(status().isNoContent());
        }
        assertThat(likes.existsById(new LikeId(bob.getId(), article.getId()))).isTrue();
        mvc.perform(get(url() + "/count")).andExpect(jsonPath("$.count").value(1));
        mvc.perform(delete(url()).header("Authorization", "Bearer " + bobToken)).andExpect(status().isNoContent());
        mvc.perform(get(url() + "/count")).andExpect(jsonPath("$.count").value(0));
    }

    @Test
    void guestsReadZeroCountButCannotWrite() throws Exception {
        mvc.perform(get(url() + "/count")).andExpect(status().isOk()).andExpect(jsonPath("$.count").value(0));
        mvc.perform(post(url())).andExpect(status().isUnauthorized());
        mvc.perform(delete(url())).andExpect(status().isUnauthorized());
        mvc.perform(post(url()).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        assertThat(likes.count()).isZero();
    }

    @Test
    void missingArticleReturns404ForEveryEndpoint() throws Exception {
        String missing = "/api/articles/" + Long.MAX_VALUE + "/likes";
        mvc.perform(post(missing).header("Authorization", "Bearer " + aliceToken)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ARTICLE_NOT_FOUND"));
        mvc.perform(delete(missing).header("Authorization", "Bearer " + aliceToken)).andExpect(status().isNotFound());
        mvc.perform(get(missing + "/count")).andExpect(status().isNotFound());
        mvc.perform(get("/api/articles/invalid/likes/count")).andExpect(status().isBadRequest());
    }

    @Test
    void userIdInRequestCannotImpersonateAnotherUser() throws Exception {
        mvc.perform(post(url()).param("userId", bob.getId().toString())
                .header("Authorization", "Bearer " + aliceToken).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("userId", bob.getId())))).andExpect(status().isNoContent());
        assertThat(likes.existsById(new LikeId(alice.getId(), article.getId()))).isTrue();
        assertThat(likes.existsById(new LikeId(bob.getId(), article.getId()))).isFalse();
        mvc.perform(delete(url()).param("userId", alice.getId().toString())
                .header("Authorization", "Bearer " + bobToken)).andExpect(status().isNoContent());
        assertThat(likes.count()).isEqualTo(1);
    }

    @Test
    void draftsFollowExistingVisibilityRules() throws Exception {
        article = articles.saveAndFlush(new Article("Draft", "private", ArticleStatus.DRAFT, alice));
        mvc.perform(get(url() + "/count")).andExpect(status().isNotFound());
        mvc.perform(get(url() + "/count").header("Authorization", "Bearer " + bobToken)).andExpect(status().isNotFound());
        mvc.perform(post(url()).header("Authorization", "Bearer " + bobToken)).andExpect(status().isNotFound());
        mvc.perform(delete(url()).header("Authorization", "Bearer " + bobToken)).andExpect(status().isNotFound());
        like(aliceToken);
        mvc.perform(get(url() + "/count").header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void databaseCompositePrimaryKeyPreventsDuplicates() throws Exception {
        like(aliceToken);
        assertThatThrownBy(() -> jdbc.update(
                "insert into dbo.jecblog_likes(user_id,article_id,created_at) values (?,?,CURRENT_TIMESTAMP)",
                alice.getId(), article.getId()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(likes.count()).isEqualTo(1);
    }

    @Test
    void concurrentDuplicateRequestsBothSucceedWithOneRecord() throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        Callable<Integer> request = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) throw new IllegalStateException("Start timed out");
            return mvc.perform(post(url()).header("Authorization", "Bearer " + aliceToken))
                    .andReturn().getResponse().getStatus();
        };
        try {
            var first = executor.submit(request);
            var second = executor.submit(request);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(first.get(20, TimeUnit.SECONDS)).isEqualTo(204);
            assertThat(second.get(20, TimeUnit.SECONDS)).isEqualTo(204);
            assertThat(likes.count()).isEqualTo(1);
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void deletingArticleRemovesItsLikesAndDoesNotAffectOtherArticlesOrUsers() throws Exception {
        like(aliceToken);
        like(bobToken);
        Article other = articles.saveAndFlush(new Article("Other", "body", ArticleStatus.PUBLISHED, bob));
        mvc.perform(post("/api/articles/" + other.getId() + "/likes")
                .header("Authorization", "Bearer " + bobToken)).andExpect(status().isNoContent());
        mvc.perform(delete("/api/articles/" + article.getId()).header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());
        assertThat(likes.count()).isEqualTo(3);
        mvc.perform(delete("/api/articles/" + article.getId()).header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isNoContent());
        assertThat(likes.countByIdArticleId(article.getId())).isZero();
        assertThat(likes.countByIdArticleId(other.getId())).isEqualTo(1);
        assertThat(users.count()).isEqualTo(2);
        mvc.perform(get(url() + "/count")).andExpect(status().isNotFound());
    }

    @Test
    void deletedAccountCannotLikeOrUnlike() throws Exception {
        users.deleteById(bob.getId());
        mvc.perform(post(url()).header("Authorization", "Bearer " + bobToken)).andExpect(status().isUnauthorized());
        mvc.perform(delete(url()).header("Authorization", "Bearer " + bobToken)).andExpect(status().isUnauthorized());
    }

    @Test
    void currentLikeStatusUsesJwtAndReflectsChanges() throws Exception {
        mvc.perform(get(url()+"/me")).andExpect(status().isUnauthorized());
        mvc.perform(get(url()+"/me").header("Authorization","Bearer "+aliceToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.liked").value(false));
        like(aliceToken);
        mvc.perform(get(url()+"/me").header("Authorization","Bearer "+aliceToken))
                .andExpect(jsonPath("$.liked").value(true));
        mvc.perform(get(url()+"/me").param("userId",alice.getId().toString()).header("Authorization","Bearer "+bobToken))
                .andExpect(jsonPath("$.liked").value(false));
        mvc.perform(delete(url()).header("Authorization","Bearer "+aliceToken)).andExpect(status().isNoContent());
        mvc.perform(get(url()+"/me").header("Authorization","Bearer "+aliceToken)).andExpect(jsonPath("$.liked").value(false));
    }

    @Test
    void currentLikeStatusProtectsDraftsMissingArticlesAndDeletedUsers() throws Exception {
        mvc.perform(get("/api/articles/"+Long.MAX_VALUE+"/likes/me").header("Authorization","Bearer "+aliceToken))
                .andExpect(status().isNotFound());
        article=articles.saveAndFlush(new Article("Private", "body", ArticleStatus.DRAFT, alice));
        mvc.perform(get(url()+"/me").header("Authorization","Bearer "+bobToken)).andExpect(status().isNotFound());
        mvc.perform(get(url()+"/me").header("Authorization","Bearer "+aliceToken)).andExpect(status().isOk());
        users.deleteById(bob.getId());
        mvc.perform(get(url()+"/me").header("Authorization","Bearer "+bobToken)).andExpect(status().isUnauthorized());
    }
}
