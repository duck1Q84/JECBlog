package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.*;
import java.util.*;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class TagCreationIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ArticleRepository articles;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;
    @Autowired TagRepository tags;
    @Autowired JdbcTemplate jdbc;
    Category category;
    Tag javaTag, springTag;
    String token;

    @BeforeEach
    void prepare() throws Exception {
        clean();
        category = categories.saveAndFlush(new Category("Backend", "backend", "Development"));
        javaTag = tags.saveAndFlush(new Tag("Java", "java"));
        springTag = tags.saveAndFlush(new Tag("Spring", "spring"));
        token = login("writer@example.com");
    }

    @AfterEach
    void clean() {
        articles.deleteAll();
        categories.deleteAll();
        tags.deleteAll();
        users.deleteAll();
    }

    String login(String email) throws Exception {
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", email, "password", "TestPass123!", "displayName", "Writer"))))
                .andExpect(status().isCreated());
        return mapper.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", email, "password", "TestPass123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }

    String body(Long categoryId, List<Long> tagIds) throws Exception {
        var body = new LinkedHashMap<String,Object>();
        body.put("title", "Article");
        body.put("content", "# Markdown");
        body.put("status", "PUBLISHED");
        body.put("categoryId", categoryId);
        body.put("tagIds", tagIds);
        return mapper.writeValueAsString(body);
    }

    JsonNode createTag(String name, String bearer) throws Exception {
        return mapper.readTree(mvc.perform(post("/api/tags").header("Authorization", "Bearer " + bearer)
                .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("name", name))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    void authenticatedCreateNormalizesAndReusesLegacyNames() throws Exception {
        assertThat(createTag("  ＪＡＶＡ　", token).get("id").asLong()).isEqualTo(javaTag.getId());
        var first = createTag("  Spring　 Boot  ", token);
        assertThat(first.get("name").asText()).isEqualTo("Spring Boot");
        assertThat(createTag("spring   boot", token).get("id").asLong()).isEqualTo(first.get("id").asLong());
        assertThat(tags.count()).isEqualTo(3);
        assertThat(first.get("slug").asText()).matches("[a-z0-9]+(?:-[a-z0-9]+)*").hasSizeLessThanOrEqualTo(100);
    }

    @Test
    void distinctPunctuationAndJapaneseNamesHaveUniqueSafeSlugs() throws Exception {
        var slugs = new HashSet<String>();
        for (String name : List.of("C++", "C#", "日本語", "機械学習", "x".repeat(100))) {
            String slug = createTag(name, token).get("slug").asText();
            assertThat(slug).matches("[a-z0-9]+(?:-[a-z0-9]+)*").hasSizeLessThanOrEqualTo(100);
            assertThat(slugs.add(slug)).isTrue();
        }
    }

    @Test
    void searchNormalizesNamesBoundsResultsAndTreatsWildcardsLiterally() throws Exception {
        createTag("Spring Boot", token);
        mvc.perform(get("/api/tags").param("q", "ＳＰＲＩＮＧ"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/tags").param("q", "%"))
                .andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(0)));
        for (int i=0; i<25; i++) tags.saveAndFlush(new Tag("Search " + i, "search-" + i));
        mvc.perform(get("/api/tags").param("q", "search")).andExpect(jsonPath("$", hasSize(20)));
        mvc.perform(get("/api/tags")).andExpect(jsonPath("$", hasSize(28)));
        mvc.perform(get("/api/tags").param("q", "x".repeat(101))).andExpect(status().isBadRequest());
    }

    @Test
    void guestAndInvalidNamesCannotCreateAndExistingTagCannotBeMutated() throws Exception {
        mvc.perform(post("/api/tags").contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"New\"}"))
                .andExpect(status().isUnauthorized());
        for (String name : List.of("", "　 ", "x".repeat(101))) {
            mvc.perform(post("/api/tags").header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content(mapper.writeValueAsString(Map.of("name", name))))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(post("/api/tags").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Java\",\"slug\":\"changed\",\"id\":999}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.slug").value("java"));
        mvc.perform(put("/api/tags/" + javaTag.getId()).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{}" )).andExpect(status().isForbidden());
        mvc.perform(delete("/api/tags/" + javaTag.getId()).header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden());
    }

    @Test
    void twoUsersCreatingEquivalentNameConcurrentlyReuseOneRow() throws Exception {
        String other = login("tag-other@example.com");
        var start = new java.util.concurrent.CountDownLatch(1);
        var pool = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var a = pool.submit(() -> { start.await(); return createTag("Concurrent　Tag", token); });
            var b = pool.submit(() -> { start.await(); return createTag("concurrent tag", other); });
            start.countDown();
            assertThat(a.get(15, java.util.concurrent.TimeUnit.SECONDS).get("id").asLong())
                    .isEqualTo(b.get(15, java.util.concurrent.TimeUnit.SECONDS).get("id").asLong());
            assertThat(tags.count()).isEqualTo(3);
        } finally { pool.shutdownNow(); }
    }

    @Test
    void occupiedSlugReturnsConflictWithoutChangingExistingTag() throws Exception {
        Tag reserved = tags.saveAndFlush(new Tag("Reserved", jp.ac.jec.jecblog.service.TagNames.slug("Candidate")));
        mvc.perform(post("/api/tags").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Candidate\"}"))
                .andExpect(status().isConflict());
        assertThat(tags.findById(reserved.getId()).orElseThrow().getName()).isEqualTo("Reserved");
        assertThat(tags.count()).isEqualTo(3);
    }

    @Test
    void legacyNamesBeyondFirstBatchCanBeFoundAndReused() throws Exception {
        for (int i=0; i<201; i++) tags.saveAndFlush(new Tag("Filler " + i, "filler-" + i));
        Tag legacy = tags.saveAndFlush(new Tag("ＬＥＧＡＣＹ　ＴＡＧ", "legacy-tag"));
        mvc.perform(get("/api/tags").param("q", "legacy tag"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(legacy.getId()));
        assertThat(createTag("legacy tag", token).get("id").asLong()).isEqualTo(legacy.getId());
        assertThat(tags.count()).isEqualTo(204);
    }

    @Test
    void newTagsBindToArticlesAndTwentyTagLimitIsEnforced() throws Exception {
        var ids = new ArrayList<Long>();
        ids.add(createTag("New Tag", token).get("id").asLong());
        for (int i=0; i<19; i++) ids.add(tags.saveAndFlush(new Tag("Limit " + i, "limit-" + i)).getId());
        mvc.perform(post("/api/articles").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(null, ids)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.tags", hasSize(20)));
        ids.add(javaTag.getId());
        mvc.perform(post("/api/articles").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(null, ids))).andExpect(status().isBadRequest());
    }
}
