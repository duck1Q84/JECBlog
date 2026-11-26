package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.stream.Stream;
import jp.ac.jec.jecblog.repository.ArticleRepository;
import jp.ac.jec.jecblog.repository.UserRepository;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ArticleIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ArticleRepository articles;
    @Autowired UserRepository users;
    String aliceToken;
    String bobToken;
    long aliceId;
    long bobId;

    @BeforeEach
    void setUp() throws Exception {
        articles.deleteAll();
        users.deleteAll();
        JsonNode alice = registerAndLogin("alice@example.com", "Alice");
        JsonNode bob = registerAndLogin("bob@example.com", "Bob");
        aliceToken = alice.get("accessToken").asText();
        bobToken = bob.get("accessToken").asText();
        aliceId = alice.get("user").get("id").asLong();
        bobId = bob.get("user").get("id").asLong();
    }

    @AfterEach
    void cleanArticles() {
        articles.deleteAll();
    }

    private JsonNode registerAndLogin(String email, String name) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email, "password", "TestPass123!", "displayName", name))))
                .andExpect(status().isCreated());
        return mapper.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(mapper.writeValueAsString(Map.of("email", email, "password", "TestPass123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    private String body(String title, String content, String status) throws Exception {
        return mapper.writeValueAsString(Map.of("title", title, "content", content, "status", status));
    }

    private JsonNode create(String token, String status) throws Exception {
        return mapper.readTree(mvc.perform(authorized(post("/api/articles"), token).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Article", "# Markdown\n\n本文", status)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void createUsesJwtAuthorAndPreservesMarkdownWithoutLeakingUserFields() throws Exception {
        String markdown = "# 日本語\n\n" + "内容".repeat(3000);
        String request = mapper.writeValueAsString(Map.of("title", "  Title  ", "content", markdown, "status", "DRAFT",
                "userId", bobId, "authorId", bobId, "author", Map.of("id", bobId)));
        var result = mvc.perform(authorized(post("/api/articles"), aliceToken).contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.title").value("Title"))
                .andExpect(jsonPath("$.content").value(markdown))
                .andExpect(jsonPath("$.author.id").value(aliceId))
                .andExpect(jsonPath("$.author.displayName").value("Alice"))
                .andExpect(jsonPath("$.author.email").doesNotExist())
                .andExpect(jsonPath("$.author.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.createdAt").isNotEmpty())
                .andExpect(jsonPath("$.updatedAt").isNotEmpty()).andReturn();
        long id = mapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
        assertThat(result.getResponse().getHeader("Location")).isEqualTo("/api/articles/" + id);
        mvc.perform(authorized(get("/api/articles/" + id), aliceToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").value(markdown));
    }

    @Test
    void guestsSeeOnlyPublishedWhileEachUserAlsoSeesTheirOwnDrafts() throws Exception {
        long published = create(aliceToken, "PUBLISHED").get("id").asLong();
        long aliceDraft = create(aliceToken, "DRAFT").get("id").asLong();
        long bobDraft = create(bobToken, "DRAFT").get("id").asLong();
        mvc.perform(get("/api/articles")).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(published));
        mvc.perform(authorized(get("/api/articles"), aliceToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(aliceDraft))
                .andExpect(jsonPath("$[1].id").value(published));
        mvc.perform(authorized(get("/api/articles"), bobToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].id").value(bobDraft))
                .andExpect(jsonPath("$[1].id").value(published));
        mvc.perform(get("/api/articles/" + published)).andExpect(status().isOk());
        mvc.perform(authorized(get("/api/articles/" + published), bobToken)).andExpect(status().isOk());
    }

    @Test
    void draftDetailIsOnlyVisibleToItsAuthor() throws Exception {
        long id = create(aliceToken, "DRAFT").get("id").asLong();
        mvc.perform(get("/api/articles/" + id)).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ARTICLE_NOT_FOUND"))
                .andExpect(jsonPath("$.content").doesNotExist());
        mvc.perform(authorized(get("/api/articles/" + id), bobToken)).andExpect(status().isNotFound());
        mvc.perform(authorized(get("/api/articles/" + id), aliceToken)).andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void authorCanEditPublishUnpublishAndDelete() throws Exception {
        JsonNode initial = create(aliceToken, "DRAFT");
        long id = initial.get("id").asLong();
        String request = mapper.writeValueAsString(Map.of("title", "Updated", "content", "## Updated", "status", "PUBLISHED",
                "authorId", bobId, "userId", bobId));
        String response = mvc.perform(authorized(put("/api/articles/" + id), aliceToken)
                        .contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Updated"))
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.author.id").value(aliceId))
                .andReturn().getResponse().getContentAsString();
        JsonNode updated = mapper.readTree(response);
        assertThat(updated.get("createdAt").asText()).isEqualTo(initial.get("createdAt").asText());
        assertThat(java.time.LocalDateTime.parse(updated.get("updatedAt").asText()))
                .isAfterOrEqualTo(java.time.LocalDateTime.parse(initial.get("updatedAt").asText()));
        mvc.perform(get("/api/articles/" + id)).andExpect(status().isOk());
        mvc.perform(authorized(put("/api/articles/" + id), aliceToken).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Private again", "draft body", "DRAFT"))).andExpect(status().isOk());
        mvc.perform(get("/api/articles/" + id)).andExpect(status().isNotFound());
        mvc.perform(authorized(delete("/api/articles/" + id), aliceToken))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        assertThat(articles.existsById(id)).isFalse();
        assertThat(users.count()).isEqualTo(2);
        mvc.perform(authorized(get("/api/articles/" + id), aliceToken)).andExpect(status().isNotFound());
    }

    @ParameterizedTest
    @ValueSource(strings = {"DRAFT", "PUBLISHED"})
    void anotherUserCannotEditOrDeleteRegardlessOfStatus(String articleStatus) throws Exception {
        long id = create(aliceToken, articleStatus).get("id").asLong();
        mvc.perform(authorized(put("/api/articles/" + id), bobToken).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Hacked", "changed", "PUBLISHED")))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(authorized(delete("/api/articles/" + id), bobToken))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(authorized(get("/api/articles/" + id), aliceToken))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Article"))
                .andExpect(jsonPath("$.status").value(articleStatus));
    }

    @Test
    void guestsCannotWriteAndInvalidTokensAreRejected() throws Exception {
        long id = create(aliceToken, "PUBLISHED").get("id").asLong();
        mvc.perform(post("/api/articles").contentType(MediaType.APPLICATION_JSON).content(body("X", "Y", "DRAFT")))
                .andExpect(status().isUnauthorized());
        mvc.perform(put("/api/articles/" + id).contentType(MediaType.APPLICATION_JSON).content(body("X", "Y", "DRAFT")))
                .andExpect(status().isUnauthorized());
        mvc.perform(delete("/api/articles/" + id)).andExpect(status().isUnauthorized());
        mvc.perform(authorized(get("/api/articles"), "invalid")).andExpect(status().isUnauthorized());
        mvc.perform(authorized(post("/api/articles"), "invalid").contentType(MediaType.APPLICATION_JSON)
                .content(body("X", "Y", "DRAFT"))).andExpect(status().isUnauthorized());
        assertThat(articles.count()).isEqualTo(1);
    }

    @Test
    void fiftyCharacterTitleCanBeCreatedAndUpdated() throws Exception {
        String title = "a".repeat(50);
        var response = mvc.perform(authorized(post("/api/articles"), aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content(body(title, "Body", "DRAFT")))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.title").value(title))
                .andReturn().getResponse().getContentAsString();
        long id = mapper.readTree(response).get("id").asLong();
        mvc.perform(authorized(put("/api/articles/" + id), aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content(body(title, "Updated", "DRAFT")))
                .andExpect(status().isOk()).andExpect(jsonPath("$.title").value(title));
    }

    static Stream<Arguments> invalidBodies() {
        return Stream.of(
                Arguments.of("{}", "title"),
                Arguments.of("{\"title\":\"   \",\"content\":\"body\",\"status\":\"DRAFT\"}", "title"),
                Arguments.of("{\"title\":\"title\",\"content\":\" \",\"status\":\"DRAFT\"}", "content"),
                Arguments.of("{\"title\":\"title\",\"content\":\"body\"}", "status"),
                Arguments.of("{\"title\":\"" + "a".repeat(51) + "\",\"content\":\"body\",\"status\":\"DRAFT\"}", "title"),
                Arguments.of("{\"title\":\"title\",\"content\":\"" + "a".repeat(100001) + "\",\"status\":\"DRAFT\"}", "content"));
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
    void invalidCreateAndUpdateAreRejectedWithoutModifyingData(String request, String field) throws Exception {
        long id = create(aliceToken, "DRAFT").get("id").asLong();
        mvc.perform(authorized(post("/api/articles"), aliceToken).contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors." + field).isNotEmpty());
        mvc.perform(authorized(put("/api/articles/" + id), aliceToken).contentType(MediaType.APPLICATION_JSON).content(request))
                .andExpect(status().isBadRequest());
        assertThat(articles.count()).isEqualTo(1);
        mvc.perform(authorized(get("/api/articles/" + id), aliceToken)).andExpect(jsonPath("$.title").value("Article"));
    }

    @Test
    void invalidStatusAndMalformedIdReturn400AndMissingArticleReturns404() throws Exception {
        mvc.perform(authorized(post("/api/articles"), aliceToken).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Title", "Body", "INVALID"))).andExpect(status().isBadRequest());
        mvc.perform(get("/api/articles/not-a-number")).andExpect(status().isBadRequest());
        long missing = Long.MAX_VALUE;
        mvc.perform(get("/api/articles/" + missing)).andExpect(status().isNotFound());
        mvc.perform(authorized(put("/api/articles/" + missing), aliceToken).contentType(MediaType.APPLICATION_JSON)
                        .content(body("Title", "Body", "DRAFT"))).andExpect(status().isNotFound());
        mvc.perform(authorized(delete("/api/articles/" + missing), aliceToken)).andExpect(status().isNotFound());
    }

    @Test
    void tokenForDeletedAccountCannotCreateArticles() throws Exception {
        users.deleteById(aliceId);
        mvc.perform(authorized(post("/api/articles"), aliceToken).contentType(MediaType.APPLICATION_JSON)
                .content(body("Title", "Body", "DRAFT"))).andExpect(status().isUnauthorized());
        assertThat(articles.count()).isZero();
    }

    @Test
    void emptyPublicListReturnsEmptyArray() throws Exception {
        mvc.perform(get("/api/articles")).andExpect(status().isOk()).andExpect(content().json("[]"));
    }

    @Test
    void coverImageCanBeCreatedChangedReadAndCleared() throws Exception {
        var body = mapper.createObjectNode().put("title", "Cover").put("content", "Body")
                .put("status", "PUBLISHED").put("coverImageUrl", "https://example.com/first.png");
        var created = mapper.readTree(mvc.perform(authorized(post("/api/articles"), aliceToken)
                .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.coverImageUrl").value("https://example.com/first.png"))
                .andReturn().getResponse().getContentAsString());
        long id = created.get("id").asLong();
        mvc.perform(get("/api/articles/"+id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.coverImageUrl").value("https://example.com/first.png"));
        mvc.perform(get("/api/articles/search").param("publicOnly", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].coverImageUrl").value("https://example.com/first.png"));
        body.put("coverImageUrl", "http://example.com/second.png");
        mvc.perform(authorized(put("/api/articles/"+id), bobToken).contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isForbidden());
        mvc.perform(authorized(put("/api/articles/"+id), aliceToken).contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.coverImageUrl").value("http://example.com/second.png"));
        body.putNull("coverImageUrl");
        mvc.perform(authorized(put("/api/articles/"+id), aliceToken).contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.coverImageUrl").doesNotExist());
        assertThat(articles.findById(id).orElseThrow().getCoverImageUrl()).isNull();
    }

    @Test
    void unsafeOrTooLongCoverUrlsAreRejected() throws Exception {
        for (String url : new String[]{"javascript:alert(1)", "data:image/svg+xml,test", "//example.com/image.png",
                "https://user:password@example.com/image.png", "https://", "https://example.com/" + "a".repeat(1000)}) {
            mvc.perform(authorized(post("/api/articles"), aliceToken).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of("title", "Cover", "content", "Body", "status", "DRAFT", "coverImageUrl", url))))
                    .andExpect(status().isBadRequest());
        }
        assertThat(articles.count()).isZero();
    }
}
