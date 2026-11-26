package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.*;
import java.util.Map;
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
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CommentIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired ArticleRepository articles;
    @Autowired CommentRepository comments;
    @Autowired LikeRepository likes;
    @Autowired JdbcTemplate jdbc;
    @Autowired PasswordEncoder encoder;
    User alice, bob;
    Article article;
    String aliceToken, bobToken;

    @BeforeEach
    void prepare() throws Exception {
        clean();
        alice = users.saveAndFlush(new User("comment-alice@example.com", encoder.encode("TestPass123!"), "Alice"));
        bob = users.saveAndFlush(new User("comment-bob@example.com", encoder.encode("TestPass123!"), "Bob"));
        aliceToken = login(alice);
        bobToken = login(bob);
        article = articles.saveAndFlush(new Article("Comment test", "body", ArticleStatus.PUBLISHED, alice));
    }

    @AfterEach
    void clean() {
        jdbc.update("update dbo.jecblog_comments set parent_comment_id = null");
        comments.deleteAllInBatch();
        likes.deleteAll();
        articles.deleteAll();
        users.deleteAll();
    }

    String login(User user) throws Exception {
        return mapper.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", user.getEmail(), "password", "TestPass123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }

    String url() { return "/api/articles/" + article.getId() + "/comments"; }

    JsonNode create(String token, String content, Long parentId) throws Exception {
        var body = mapper.createObjectNode().put("content", content);
        if (parentId != null) body.put("parentCommentId", parentId);
        return mapper.readTree(mvc.perform(post(url()).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void guestsReadEmptyListAndCreatedCommentDtoInAscendingOrder() throws Exception {
        mvc.perform(get(url())).andExpect(status().isOk()).andExpect(content().json("[]"));
        JsonNode first = create(aliceToken, "  First 日本語  ", null);
        JsonNode second = create(bobToken, "Second", null);
        assertThat(first.get("content").asText()).isEqualTo("First 日本語");
        mvc.perform(get(url())).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(first.get("id").asLong()))
                .andExpect(jsonPath("$[1].id").value(second.get("id").asLong()))
                .andExpect(jsonPath("$[0].author.id").value(alice.getId()))
                .andExpect(jsonPath("$[0].author.displayName").value("Alice"))
                .andExpect(jsonPath("$[0].author.email").doesNotExist())
                .andExpect(jsonPath("$[0].author.passwordHash").doesNotExist())
                .andExpect(jsonPath("$[0].hidden").value(false))
                .andExpect(jsonPath("$[0].parentCommentId").doesNotExist())
                .andExpect(jsonPath("$[0].createdAt").isNotEmpty())
                .andExpect(jsonPath("$[0].updatedAt").isNotEmpty());
    }

    @Test
    void replyThreadSurvivesSoftDeletionButHiddenParentRejectsNewActions() throws Exception {
        JsonNode parent = create(aliceToken, "Private original", null);
        long parentId = parent.get("id").asLong();
        JsonNode reply = create(bobToken, "Reply", parentId);
        long replyId = reply.get("id").asLong();
        JsonNode nested = create(aliceToken, "Nested", replyId);
        mvc.perform(delete("/api/comments/" + parentId).header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        mvc.perform(delete("/api/comments/" + parentId).header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
        assertThat(comments.count()).isEqualTo(3);
        assertThat(comments.findById(parentId).orElseThrow().isHidden()).isTrue();
        mvc.perform(get(url())).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].content").value("[deleted]"))
                .andExpect(jsonPath("$[0].author").doesNotExist())
                .andExpect(jsonPath("$[0].hidden").value(true))
                .andExpect(jsonPath("$[0].createdAt").value(parent.get("createdAt").asText()))
                .andExpect(jsonPath("$[1].parentCommentId").value(parentId))
                .andExpect(jsonPath("$[1].content").value("Reply"))
                .andExpect(jsonPath("$[2].parentCommentId").value(replyId));
        for (String token : new String[]{aliceToken, bobToken}) {
            mvc.perform(post(url()).header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of("content", "Rejected reply", "parentCommentId", parentId))))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
        }
        assertThat(comments.count()).isEqualTo(3);
        create(bobToken, "Reply to surviving child", replyId);
        mvc.perform(delete("/api/comments/" + replyId).header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isNoContent());
        assertThat(comments.existsById(nested.get("id").asLong())).isTrue();
    }

    @Test
    void otherUserCannotDeleteEvenIfTheyOwnTheArticleOrSupplyUserId() throws Exception {
        long id = create(bobToken, "Bob comment", null).get("id").asLong();
        mvc.perform(delete("/api/comments/" + id).param("userId", bob.getId().toString())
                .header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        assertThat(comments.findById(id).orElseThrow().isHidden()).isFalse();
    }

    @Test
    void authorAndHiddenFlagCannotBeForgedAndParentCannotBeChanged() throws Exception {
        mvc.perform(post(url()).param("userId", bob.getId().toString()).header("Authorization", "Bearer " + aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of(
                        "content", "Real author", "userId", bob.getId(), "id", 999999,
                        "isHidden", true, "hidden", true, "articleId", Long.MAX_VALUE))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.author.id").value(alice.getId()))
                .andExpect(jsonPath("$.articleId").value(article.getId())).andExpect(jsonPath("$.hidden").value(false));
        long id = comments.findByArticleIdOrderByCreatedAtAscIdAsc(article.getId()).get(0).getId();
        mvc.perform(put("/api/comments/" + id).header("Authorization", "Bearer " + aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"parentCommentId\":" + id + "}"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void missingAndCrossArticleParentsReturn404() throws Exception {
        long parentId = create(aliceToken, "Parent", null).get("id").asLong();
        article = articles.saveAndFlush(new Article("Other", "body", ArticleStatus.PUBLISHED, alice));
        for (long parent : new long[]{parentId, Long.MAX_VALUE}) {
            mvc.perform(post(url()).header("Authorization", "Bearer " + bobToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of("content", "Reply", "parentCommentId", parent))))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
        }
        assertThat(comments.count()).isEqualTo(1);
    }

    @Test
    void invalidContentAndParentIdsReturn400() throws Exception {
        for (String body : new String[]{"{}", "{\"content\":null}", "{\"content\":\"   \"}",
                mapper.writeValueAsString(Map.of("content", "a".repeat(2001))),
                "{\"content\":\"Reply\",\"parentCommentId\":0}",
                "{\"content\":\"Reply\",\"parentCommentId\":-1}"}) {
            mvc.perform(post(url()).header("Authorization", "Bearer " + aliceToken)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
        }
        assertThat(comments.count()).isZero();
        create(aliceToken, "a".repeat(2000), null);
    }

    @Test
    void unauthorizedRequestsAndDeletedAccountsAreRejected() throws Exception {
        long id = create(aliceToken, "Comment", null).get("id").asLong();
        mvc.perform(post(url()).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Guest\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/comments/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(get(url()).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized());
        users.deleteById(bob.getId());
        mvc.perform(post(url()).header("Authorization", "Bearer " + bobToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Deleted account\"}"))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/comments/" + id).header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void missingArticleAndCommentReturn404() throws Exception {
        String missing = "/api/articles/" + Long.MAX_VALUE + "/comments";
        mvc.perform(get(missing)).andExpect(status().isNotFound());
        mvc.perform(post(missing).header("Authorization", "Bearer " + aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Comment\"}"))
                .andExpect(status().isNotFound());
        mvc.perform(delete("/api/comments/" + Long.MAX_VALUE).header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("COMMENT_NOT_FOUND"));
    }

    @Test
    void otherUsersDraftsAreNotExposed() throws Exception {
        article = articles.saveAndFlush(new Article("Draft", "body", ArticleStatus.DRAFT, alice));
        create(aliceToken, "Draft comment", null);
        mvc.perform(get(url())).andExpect(status().isNotFound());
        mvc.perform(get(url()).header("Authorization", "Bearer " + bobToken)).andExpect(status().isNotFound());
        mvc.perform(get(url()).header("Authorization", "Bearer " + aliceToken)).andExpect(status().isOk());
        mvc.perform(post(url()).header("Authorization", "Bearer " + bobToken)
                .contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"Forbidden\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deletingArticleCleansThreadAndLikesWithoutAffectingOtherArticles() throws Exception {
        long parentId = create(aliceToken, "Parent", null).get("id").asLong();
        long replyId = create(bobToken, "Reply", parentId).get("id").asLong();
        create(aliceToken, "Nested", replyId);
        mvc.perform(post("/api/articles/" + article.getId() + "/likes")
                .header("Authorization", "Bearer " + bobToken)).andExpect(status().isNoContent());
        Article other = articles.saveAndFlush(new Article("Other", "body", ArticleStatus.PUBLISHED, bob));
        mvc.perform(post("/api/articles/" + other.getId() + "/comments")
                .header("Authorization", "Bearer " + bobToken).contentType(MediaType.APPLICATION_JSON)
                .content("{\"content\":\"Keep me\"}")).andExpect(status().isCreated());
        mvc.perform(delete("/api/articles/" + article.getId()).header("Authorization", "Bearer " + bobToken))
                .andExpect(status().isForbidden());
        assertThat(comments.count()).isEqualTo(4);
        mvc.perform(delete("/api/articles/" + article.getId()).header("Authorization", "Bearer " + aliceToken))
                .andExpect(status().isNoContent());
        assertThat(comments.count()).isEqualTo(1);
        assertThat(likes.count()).isZero();
        assertThat(users.count()).isEqualTo(2);
    }

    @Test
    void databaseRejectsDirectSelfReference() throws Exception {
        long id = create(aliceToken, "Comment", null).get("id").asLong();
        assertThatThrownBy(() -> jdbc.update("update dbo.jecblog_comments set parent_comment_id = ? where id = ?", id, id))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
    }
}
