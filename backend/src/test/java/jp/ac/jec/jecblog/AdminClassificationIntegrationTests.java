package jp.ac.jec.jecblog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import jp.ac.jec.jecblog.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

// Not @Transactional: the delete/lock test needs real commits. Data is removed after each test.
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:admin_classifications;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS dbo")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AdminClassificationIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired ArticleRepository articles;
    @Autowired CategoryRepository categories;
    @Autowired TagRepository tags;
    @Autowired AdminTagService tagAdmin;
    @Autowired AdminCategoryService categoryAdmin;
    @Autowired ArticleService ordinary;
    @Autowired JwtService jwt;
    @Autowired JdbcTemplate jdbc;
    @Autowired TransactionTemplate transaction;

    User admin, author;
    String adminToken, userToken;

    @BeforeEach
    void setup() {
        admin = new User("admin@example.test", "unused-test-hash", "Admin");
        admin.changeRole(Role.ADMIN);
        users.saveAndFlush(admin);
        author = users.saveAndFlush(new User("author@example.test", "unused-test-hash", "Writer"));
        adminToken = jwt.issue(admin);
        userToken = jwt.issue(author);
    }

    @AfterEach
    void clean() {
        articles.deleteAll();
        tags.deleteAll();
        categories.deleteAll();
        users.deleteAll();
    }

    Article article(String title, ArticleStatus status, Category category, Tag... used) {
        var a = new Article(title, "body", status, author);
        a.classify(category, Set.of(used));
        return articles.saveAndFlush(a);
    }

    ResultActions send(org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder request, String token, String json) throws Exception {
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (json != null) request.contentType(MediaType.APPLICATION_JSON).content(json);
        return mvc.perform(request);
    }

    long joinRows() {
        return jdbc.queryForObject("select count(*) from dbo.jecblog_article_tags", Long.class);
    }

    @Test
    void onlyAdminsCanUseManagementApis() throws Exception {
        var c = categories.saveAndFlush(new Category("Backend", "backend", null));
        var t = tags.saveAndFlush(new Tag("Java", "java"));
        String category = "{\"name\":\"X\",\"slug\":\"x\"}";
        for (String token : new String[] {null, userToken}) {
            int expected = token == null ? 401 : 403;
            send(get("/api/admin/categories"), token, null).andExpect(status().is(expected));
            send(post("/api/admin/categories"), token, category).andExpect(status().is(expected));
            send(put("/api/admin/categories/" + c.getId()), token, category).andExpect(status().is(expected));
            send(get("/api/admin/tags"), token, null).andExpect(status().is(expected));
            send(post("/api/admin/tags"), token, category).andExpect(status().is(expected));
            send(put("/api/admin/tags/" + t.getId()), token, category).andExpect(status().is(expected));
            send(delete("/api/admin/tags/" + t.getId()), token, null).andExpect(status().is(expected));
        }
        // The public classification APIs stay read-only for ordinary users.
        send(post("/api/categories"), userToken, category).andExpect(status().isForbidden());
        send(delete("/api/tags/" + t.getId()), userToken, null).andExpect(status().isForbidden());
        assertThat(categories.findById(c.getId()).orElseThrow().getName()).isEqualTo("Backend");
        assertThat(tags.existsById(t.getId())).isTrue();
    }

    @Test
    void listSearchPagingAndArticleCounts() throws Exception {
        var backend = categories.saveAndFlush(new Category("Backend", "backend", null));
        categories.saveAndFlush(new Category("Frontend", "frontend", null));
        categories.saveAndFlush(new Category("100%_Test", "percent", null));
        var java = tags.saveAndFlush(new Tag("Java", "java"));
        tags.saveAndFlush(new Tag("Vue", "vue"));
        article("Published", ArticleStatus.PUBLISHED, backend, java);
        article("Draft", ArticleStatus.DRAFT, backend, java);
        var removed = article("Removed", ArticleStatus.PUBLISHED, backend, java);
        removed.adminDelete();
        articles.saveAndFlush(removed);

        send(get("/api/admin/categories?size=2"), adminToken, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(3)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[0].name").value("100%_Test"))
                .andExpect(jsonPath("$.content[1].name").value("Backend"))
                .andExpect(jsonPath("$.content[1].articleCount").value(2));
        assertThat(categoryAdmin.list("front", 0, 20).content()).extracting(c -> c.slug()).containsExactly("frontend");
        assertThat(categoryAdmin.list("%_", 0, 20).content()).extracting(c -> c.slug()).containsExactly("percent");
        assertThat(categoryAdmin.list("percent", 0, 20).totalElements()).isEqualTo(1);

        send(get("/api/admin/tags?q=jav"), adminToken, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].articleCount").value(2));
        send(get("/api/admin/tags/" + java.getId()), adminToken, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("java")).andExpect(jsonPath("$.articleCount").value(2));

        for (String query : List.of("page=-1", "size=0", "size=101", "q=" + "a".repeat(201))) {
            send(get("/api/admin/categories?" + query), adminToken, null).andExpect(status().isBadRequest());
            send(get("/api/admin/tags?" + query), adminToken, null).andExpect(status().isBadRequest());
        }
        send(get("/api/admin/categories/0"), adminToken, null).andExpect(status().isBadRequest());
        send(get("/api/admin/categories/999999"), adminToken, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CATEGORY_NOT_FOUND"));
        send(get("/api/admin/tags/999999"), adminToken, null).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TAG_NOT_FOUND"));
    }

    @Test
    void createCategoryNormalizesAndRejectsDuplicatesAndInvalidInput() throws Exception {
        send(post("/api/admin/categories"), adminToken, "{\"name\":\"  バックエンド \",\"slug\":\" Backend \",\"description\":\"  \"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("バックエンド"))
                .andExpect(jsonPath("$.slug").value("backend")).andExpect(jsonPath("$.description").doesNotExist())
                .andExpect(jsonPath("$.articleCount").value(0));
        categories.saveAndFlush(new Category("Java", "java-lang", null));
        // Same name after NFKC/case normalization, or same slug, is a 409 with a field-specific code.
        send(post("/api/admin/categories"), adminToken, "{\"name\":\"ＪＡＶＡ\",\"slug\":\"other\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CATEGORY_NAME_EXISTS"));
        send(post("/api/admin/categories"), adminToken, "{\"name\":\"Other\",\"slug\":\"backend\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CATEGORY_SLUG_EXISTS"));
        for (String body : List.of("{}", "{\"name\":\" \",\"slug\":\"ok\"}", "{\"name\":\"OK\",\"slug\":\"bad slug\"}",
                "{\"name\":\"OK\",\"slug\":\"-bad\"}", "{\"name\":\"OK\",\"slug\":\"bad--slug\"}", "{\"name\":\"OK\",\"slug\":\"日本語\"}",
                "{\"name\":\"" + "a".repeat(101) + "\",\"slug\":\"ok\"}", "{\"name\":\"OK\",\"slug\":\"" + "a".repeat(101) + "\"}",
                "{\"name\":\"OK\",\"slug\":\"ok\",\"description\":\"" + "a".repeat(1001) + "\"}")) {
            send(post("/api/admin/categories"), adminToken, body).andExpect(status().isBadRequest());
        }
        assertThat(categories.count()).isEqualTo(2);
        // Categories have no delete API.
        var id = categories.findAll().get(0).getId();
        send(delete("/api/admin/categories/" + id), adminToken, null).andExpect(status().isMethodNotAllowed());
        assertThat(categories.existsById(id)).isTrue();
    }

    @Test
    void updateCategoryKeepsArticlesAndChangesPublicFilterSlug() throws Exception {
        var c = categories.saveAndFlush(new Category("Backend", "backend", "old"));
        categories.saveAndFlush(new Category("Frontend", "frontend", null));
        var a = article("Published", ArticleStatus.PUBLISHED, c);
        LocalDateTime before = categories.findById(c.getId()).orElseThrow().getUpdatedAt();

        // Changing only letter case of its own name is allowed.
        send(put("/api/admin/categories/" + c.getId()), adminToken, "{\"name\":\"BACKEND\",\"slug\":\"server-side\",\"description\":\"API\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("BACKEND"))
                .andExpect(jsonPath("$.slug").value("server-side")).andExpect(jsonPath("$.description").value("API"))
                .andExpect(jsonPath("$.articleCount").value(1));
        assertThat(categories.findById(c.getId()).orElseThrow().getUpdatedAt()).isAfterOrEqualTo(before);
        assertThat(articles.findById(a.getId()).orElseThrow().getCategory().getId()).isEqualTo(c.getId());
        assertThat(ordinary.browse("", "server-side", List.of(), "newest", 0, 10).totalElements()).isEqualTo(1);
        assertThat(ordinary.browse("", "backend", List.of(), "newest", 0, 10).totalElements()).isZero();

        send(put("/api/admin/categories/" + c.getId()), adminToken, "{\"name\":\"frontend\",\"slug\":\"x\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CATEGORY_NAME_EXISTS"));
        send(put("/api/admin/categories/" + c.getId()), adminToken, "{\"name\":\"X\",\"slug\":\"frontend\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("CATEGORY_SLUG_EXISTS"));
        send(put("/api/admin/categories/999999"), adminToken, "{\"name\":\"X\",\"slug\":\"x\"}").andExpect(status().isNotFound());
        assertThat(categories.findById(c.getId()).orElseThrow().getSlug()).isEqualTo("server-side");
    }

    @Test
    void createAndRenameTagsShareTheUserTagNameRule() throws Exception {
        var java = tags.saveAndFlush(new Tag("Java", "java"));
        send(post("/api/admin/tags"), adminToken, "{\"name\":\" Spring   Boot \",\"slug\":\"spring-boot\"}")
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Spring Boot"))
                .andExpect(jsonPath("$.slug").value("spring-boot"));
        send(post("/api/admin/tags"), adminToken, "{\"name\":\"ｊａｖａ\",\"slug\":\"java2\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TAG_NAME_EXISTS"));
        send(post("/api/admin/tags"), adminToken, "{\"name\":\"Kotlin\",\"slug\":\"java\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TAG_SLUG_EXISTS"));
        send(post("/api/admin/tags"), adminToken, "{\"name\":\"Kotlin\",\"slug\":\"Bad_Slug\"}").andExpect(status().isBadRequest());

        send(put("/api/admin/tags/" + java.getId()), adminToken, "{\"name\":\"JAVA\",\"slug\":\"java-lang\"}")
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("JAVA")).andExpect(jsonPath("$.slug").value("java-lang"));
        send(put("/api/admin/tags/" + java.getId()), adminToken, "{\"name\":\"spring boot\",\"slug\":\"java-lang\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("TAG_NAME_EXISTS"));
        // Ordinary users creating "java" now reuse the renamed tag instead of making a duplicate.
        send(post("/api/tags"), userToken, "{\"name\":\"java\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(java.getId()));
        assertThat(tags.count()).isEqualTo(2);
    }

    @Test
    void deleteTagDetachesFromAllArticlesIncludingAdminDeleted() throws Exception {
        var c = categories.saveAndFlush(new Category("Backend", "backend", null));
        var spam = tags.saveAndFlush(new Tag("Spam", "spam"));
        var kept = tags.saveAndFlush(new Tag("Java", "java"));
        var published = article("Published", ArticleStatus.PUBLISHED, c, spam, kept);
        article("Draft", ArticleStatus.DRAFT, null, spam);
        var removed = article("Removed", ArticleStatus.PUBLISHED, null, spam);
        removed.adminDelete();
        articles.saveAndFlush(removed);
        LocalDateTime updatedBefore = articles.findById(published.getId()).orElseThrow().getUpdatedAt();
        assertThat(joinRows()).isEqualTo(4);

        send(delete("/api/admin/tags/" + spam.getId()), adminToken, null).andExpect(status().isNoContent());

        assertThat(tags.existsById(spam.getId())).isFalse();
        assertThat(joinRows()).isEqualTo(1);
        assertThat(articles.count()).isEqualTo(3);
        var reloaded = transaction.execute(s -> {
            var a = articles.findById(published.getId()).orElseThrow();
            return List.of(a.getTags().stream().map(Tag::getId).toList(), a.getUpdatedAt(), a.getCategory().getId());
        });
        assertThat(reloaded.get(0)).isEqualTo(List.of(kept.getId()));
        assertThat(reloaded.get(1)).isEqualTo(updatedBefore);
        assertThat(reloaded.get(2)).isEqualTo(c.getId());

        send(delete("/api/admin/tags/" + spam.getId()), adminToken, null).andExpect(status().isNotFound());
        send(delete("/api/admin/tags/0"), adminToken, null).andExpect(status().isBadRequest());
        // Saving an article with the deleted tag id is rejected, not a 500.
        send(put("/api/articles/" + published.getId()), userToken,
                "{\"title\":\"Published\",\"content\":\"body\",\"status\":\"PUBLISHED\",\"tagIds\":[" + spam.getId() + "]}")
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TAG_NOT_FOUND"));
    }

    @Test
    void tagDeleteWaitsForAnArticleSaveHoldingTheTagLock() throws Exception {
        var tag = tags.saveAndFlush(new Tag("Race", "race"));
        var target = articles.saveAndFlush(new Article("Target", "body", ArticleStatus.DRAFT, author));
        var locked = new CountDownLatch(1);
        var pool = Executors.newFixedThreadPool(2);
        try {
            // Mirrors ArticleService.classify: lock the tags, then write article_tags and commit.
            var save = pool.submit(() -> transaction.executeWithoutResult(s -> {
                var found = tags.lockAllByIds(List.of(tag.getId()));
                locked.countDown();
                sleep(300);
                var a = articles.findById(target.getId()).orElseThrow();
                a.classify(null, Set.copyOf(found));
                articles.flush();
            }));
            assertThat(locked.await(10, TimeUnit.SECONDS)).isTrue();
            var remove = pool.submit(() -> tagAdmin.delete(tag.getId()));
            save.get(15, TimeUnit.SECONDS);
            remove.get(15, TimeUnit.SECONDS);
        } finally {
            pool.shutdownNow();
        }
        assertThat(tags.existsById(tag.getId())).isFalse();
        assertThat(joinRows()).isZero();
        assertThat(articles.existsById(target.getId())).isTrue();
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
