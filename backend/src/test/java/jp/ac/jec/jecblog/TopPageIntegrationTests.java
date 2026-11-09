package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.query.fail_on_pagination_over_collection_fetch=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TopPageIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ArticleRepository articles;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;
    @Autowired TagRepository tags;
    @Autowired LikeRepository likes;
    @Autowired PasswordEncoder encoder;
    User alice, bob;
    Article first, second, third, unclassified;
    Category backend, frontend;
    Tag javaTag, spring;

    @BeforeEach
    void prepare() {
        alice = users.saveAndFlush(new User("top-alice@example.com", encoder.encode("TopPass123!"), "Alice"));
        bob = users.saveAndFlush(new User("top-bob@example.com", encoder.encode("TopPass123!"), "Bob"));
        backend = categories.saveAndFlush(new Category("Backend", "backend", null));
        frontend = categories.saveAndFlush(new Category("Frontend", "frontend", null));
        javaTag = tags.saveAndFlush(new Tag("Java", "java"));
        spring = tags.saveAndFlush(new Tag("SpringBoot", "springboot"));
        first = article("JWT title 100%_", "body", ArticleStatus.PUBLISHED, alice, backend, javaTag, spring);
        second = article("Content match", "JWT in content", ArticleStatus.PUBLISHED, alice, backend, javaTag);
        third = article("Other category", "body", ArticleStatus.PUBLISHED, bob, frontend, javaTag, spring);
        unclassified = article("Unclassified", "body", ArticleStatus.PUBLISHED, bob, null);
        article("JWT own draft", "body", ArticleStatus.DRAFT, alice, backend, javaTag, spring);
        article("JWT other draft", "body", ArticleStatus.DRAFT, bob, backend, javaTag, spring);
    }

    Article article(String title, String body, ArticleStatus status, User user, Category category, Tag... selected) {
        Article value = new Article(title, body, status, user);
        value.classify(category, new LinkedHashSet<>(List.of(selected)));
        return articles.saveAndFlush(value);
    }

    org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder query() {
        return get("/api/articles/search").param("publicOnly", "true");
    }

    @Test void guestGetsOnlyPublishedIncludingUnclassified() throws Exception {
        mvc.perform(query()).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(4))
            .andExpect(jsonPath("$.content[*].status", everyItem(is("PUBLISHED"))))
            .andExpect(jsonPath("$.content[0].author.passwordHash").doesNotExist());
    }

    @Test void signedInAuthorStillCannotSeeDraftsOnTop() throws Exception {
        String token = mapper.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
            .content(mapper.writeValueAsString(Map.of("email", alice.getEmail(), "password", "TopPass123!"))))
            .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("accessToken").asText();
        mvc.perform(query().header("Authorization", "Bearer " + token))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(4))
            .andExpect(jsonPath("$.content[*].status", everyItem(is("PUBLISHED"))));
    }

    @Test void categoryOnly() throws Exception {
        mvc.perform(query().param("category", "backend")).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.content[*].category.slug", everyItem(is("backend"))));
    }

    @Test void tagOnly() throws Exception {
        mvc.perform(query().param("tag", "java")).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(3));
    }

    @Test void multipleTagsAreAndAndDuplicateTagsDoNotDuplicateResults() throws Exception {
        mvc.perform(query().param("tag", "java", "springboot", "java")).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(2))
            .andExpect(jsonPath("$.content[*].id", contains(third.getId().intValue(), first.getId().intValue())));
    }

    @Test void categoryAndTags() throws Exception {
        mvc.perform(query().param("category", "backend").param("tag", "java", "springboot"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].id").value(first.getId()));
    }

    @Test void keywordTitleAndContentCombineWithFilters() throws Exception {
        mvc.perform(query().param("q", "  JWT  ").param("category", "backend").param("tag", "java"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2));
        mvc.perform(query().param("q", "JWT").param("category", "backend").param("tag", "java", "springboot"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
            .andExpect(jsonPath("$.content[0].id").value(first.getId()));
    }

    @Test void newestPaginationAndCount() throws Exception {
        mvc.perform(query().param("size", "2")).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(4)).andExpect(jsonPath("$.totalPages").value(2))
            .andExpect(jsonPath("$.content[*].id", contains(unclassified.getId().intValue(), third.getId().intValue())));
        mvc.perform(query().param("size", "2").param("page", "1")).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[*].id", contains(second.getId().intValue(), first.getId().intValue())));
    }

    @Test void popularUsesActualLikesAndPaginatesBeforeReturningRows() throws Exception {
        likes.saveAndFlush(new Like(alice, first));
        likes.saveAndFlush(new Like(bob, first));
        likes.saveAndFlush(new Like(alice, third));
        mvc.perform(query().param("sort", "popular").param("size", "2")).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(4))
            .andExpect(jsonPath("$.content[*].id", contains(first.getId().intValue(), third.getId().intValue())));
        mvc.perform(query().param("sort", "popular").param("size", "2").param("page", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.content[*].id", contains(unclassified.getId().intValue(), second.getId().intValue())));
        mvc.perform(query().param("sort", "popular").param("category", "backend").param("tag", "springboot"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test void emptyQueryAndMissingFacetsReturnSensiblePages() throws Exception {
        mvc.perform(query().param("q", "   ")).andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(4));
        for (String key : List.of("q", "category", "tag")) {
            mvc.perform(query().param(key, "does-not-exist")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(0))).andExpect(jsonPath("$.totalElements").value(0));
        }
        mvc.perform(query().param("page", "99")).andExpect(status().isOk())
            .andExpect(jsonPath("$.content", hasSize(0))).andExpect(jsonPath("$.totalElements").value(4));
    }

    @Test void validatesParametersAndEscapesWildcards() throws Exception {
        for (String[] pair : new String[][]{{"sort","invalid"},{"page","-1"},{"size","101"},
                {"page","2147483647"},{"category","bad slug"},{"tag","bad slug"},{"q","a".repeat(201)}}) {
            mvc.perform(query().param(pair[0], pair[1])).andExpect(status().isBadRequest());
        }
        mvc.perform(query().param("q", "%_")).andExpect(status().isOk())
            .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/api/articles/search").param("q", "JWT").param("category", "backend"))
            .andExpect(status().isBadRequest());
    }

    @Autowired ArticleViewRepository views;
    @Autowired CommentRepository comments;
    @Autowired org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Autowired jp.ac.jec.jecblog.service.ArticleService articleService;

    @Test void popularWeightsViewsLikesAndCommentsAndRecalculatesEachRequest() throws Exception {
        for (int i = 0; i < 6; i++) views.saveAndFlush(new ArticleView(first));
        likes.saveAndFlush(new Like(alice, second));
        likes.saveAndFlush(new Like(bob, second));
        comments.saveAndFlush(new Comment(third, alice, null, "one"));
        comments.saveAndFlush(new Comment(third, bob, null, "two"));
        mvc.perform(query().param("sort", "popular")).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[*].id", contains(third.getId().intValue(), second.getId().intValue(),
                first.getId().intValue(), unclassified.getId().intValue())));
        comments.saveAndFlush(new Comment(unclassified, alice, null, "new activity"));
        comments.saveAndFlush(new Comment(unclassified, bob, null, "another"));
        mvc.perform(query().param("sort", "popular").param("size", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].id").value(unclassified.getId()));
    }

    @Test void popularUsesEventTimeNotArticleAgeAndExcludesHiddenComments() throws Exception {
        var old = java.time.LocalDateTime.now(java.time.ZoneOffset.UTC).minusDays(31);
        likes.saveAndFlush(new Like(alice, second));
        comments.saveAndFlush(new Comment(second, alice, null, "old"));
        views.saveAndFlush(new ArticleView(second));
        jdbc.update("update dbo.jecblog_likes set created_at = ? where article_id = ?", old, second.getId());
        jdbc.update("update dbo.jecblog_comments set created_at = ? where article_id = ?", old, second.getId());
        jdbc.update("update dbo.jecblog_article_views set created_at = ? where article_id = ?", old, second.getId());
        jdbc.update("update dbo.jecblog_articles set created_at = ? where id = ?", old.minusDays(60), first.getId());
        views.saveAndFlush(new ArticleView(first));
        Comment hidden = comments.saveAndFlush(new Comment(third, alice, null, "deleted"));
        hidden.hide(); comments.saveAndFlush(hidden);
        mvc.perform(query().param("sort", "popular")).andExpect(status().isOk())
            .andExpect(jsonPath("$.content[0].id").value(first.getId()));
    }

    @Test void thirtyDayBoundaryIsInclusiveAndFutureEventsAreExcluded() {
        var now = java.time.LocalDateTime.of(2030, 1, 31, 12, 0);
        likes.saveAndFlush(new Like(alice, first));
        comments.saveAndFlush(new Comment(second, alice, null, "too old"));
        comments.saveAndFlush(new Comment(third, alice, null, "future"));
        views.saveAndFlush(new ArticleView(unclassified));
        jdbc.update("update dbo.jecblog_likes set created_at = ? where article_id = ?", now.minusDays(30), first.getId());
        jdbc.update("update dbo.jecblog_comments set created_at = ? where article_id = ?", now.minusDays(30).minusSeconds(1), second.getId());
        jdbc.update("update dbo.jecblog_comments set created_at = ? where article_id = ?", now.plusSeconds(1), third.getId());
        jdbc.update("update dbo.jecblog_article_views set created_at = ? where article_id = ?", now, unclassified.getId());
        var page = articles.browsePublished("", null, List.of(), "popular",
                org.springframework.data.domain.PageRequest.of(0, 10), now);
        org.assertj.core.api.Assertions.assertThat(page.getContent()).extracting(Article::getId)
            .containsExactly(first.getId(), unclassified.getId(), third.getId(), second.getId());
    }

    @Test void publicDetailRecordsViewsButListsDraftsAndMissingArticlesDoNot() throws Exception {
        mvc.perform(query()).andExpect(status().isOk());
        mvc.perform(get("/api/articles/" + first.getId() + "/likes/count")).andExpect(status().isOk());
        mvc.perform(get("/api/articles/" + first.getId() + "/comments")).andExpect(status().isOk());
        articleService.get(first.getId(), alice.getId());
        org.assertj.core.api.Assertions.assertThat(views.count()).isZero();
        mvc.perform(get("/api/articles/" + first.getId())).andExpect(status().isOk());
        mvc.perform(get("/api/articles/" + first.getId())).andExpect(status().isOk());
        org.assertj.core.api.Assertions.assertThat(views.countByArticleId(first.getId())).isEqualTo(2);
        Article draft = article("private", "body", ArticleStatus.DRAFT, alice, null);
        mvc.perform(get("/api/articles/" + draft.getId())).andExpect(status().isNotFound());
        articleService.get(draft.getId(), alice.getId());
        mvc.perform(get("/api/articles/9223372036854775807")).andExpect(status().isNotFound());
        org.assertj.core.api.Assertions.assertThat(views.count()).isEqualTo(2);
    }

    @Test void deletingAnArticleAlsoRemovesOnlyItsViewEvents() {
        views.saveAndFlush(new ArticleView(first));
        views.saveAndFlush(new ArticleView(second));
        articleService.delete(first.getId(), alice.getId());
        articles.flush();
        org.assertj.core.api.Assertions.assertThat(views.countByArticleId(first.getId())).isZero();
        org.assertj.core.api.Assertions.assertThat(views.countByArticleId(second.getId())).isEqualTo(1);
    }

    @Test void popularReturnsAllMatchingArticlesRatherThanTopTenOnly() throws Exception {
        for (int i = 0; i < 9; i++) article("extra " + i, "body", ArticleStatus.PUBLISHED, alice, null);
        mvc.perform(query().param("sort", "popular").param("size", "10").param("page", "1"))
            .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(13))
            .andExpect(jsonPath("$.totalPages").value(2)).andExpect(jsonPath("$.content", hasSize(3)));
    }

    @Test void commonTagsCountOnlyPublishedArticles() throws Exception {
        var rare = tags.saveAndFlush(new Tag("Rare", "rare"));
        for (int i = 0; i < 5; i++) article("draft", "body", ArticleStatus.DRAFT, alice, null, rare);
        mvc.perform(get("/api/tags").param("sort", "usage")).andExpect(status().isOk())
            .andExpect(jsonPath("$[*].slug", contains("java", "springboot", "rare")));
        mvc.perform(get("/api/tags").param("sort", "wrong")).andExpect(status().isBadRequest());
    }
}
