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
class ClassificationIntegrationTests {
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

    JsonNode create() throws Exception {
        return mapper.readTree(mvc.perform(post("/api/articles").header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body(category.getId(), List.of(javaTag.getId(), springTag.getId(), javaTag.getId()))))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.tags", hasSize(2)))
                .andExpect(jsonPath("$.category.id").value(category.getId()))
                .andReturn().getResponse().getContentAsString());
    }

    @Test
    void guestReadsPersistedCategoriesAndTagsWithoutArticleData() throws Exception {
        create();
        mvc.perform(get("/api/categories")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        mvc.perform(get("/api/categories/" + category.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Backend")).andExpect(jsonPath("$.slug").value("backend"))
                .andExpect(jsonPath("$.createdAt").isNotEmpty()).andExpect(jsonPath("$.updatedAt").isNotEmpty())
                .andExpect(jsonPath("$.articles").doesNotExist());
        mvc.perform(get("/api/tags")).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        mvc.perform(get("/api/tags/" + javaTag.getId())).andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Java")).andExpect(jsonPath("$.slug").value("java"));
        for (String path : List.of("/api/categories", "/api/tags")) {
            mvc.perform(get(path + "/" + Long.MAX_VALUE)).andExpect(status().isNotFound());
            mvc.perform(get(path + "/invalid")).andExpect(status().isBadRequest());
        }
    }

    @Test
    void articleBindingsAreUniqueAndCanBeReplacedClearedAndDeleted() throws Exception {
        JsonNode initial = create();
        long id = initial.get("id").asLong();
        assertThat(jdbc.queryForObject("select count(*) from dbo.jecblog_article_tags where article_id = ?", Integer.class, id)).isEqualTo(2);
        assertThatThrownBy(() -> jdbc.update("insert into dbo.jecblog_article_tags(article_id,tag_id) values (?,?)", id, javaTag.getId()))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        Category other = categories.saveAndFlush(new Category("Frontend", "frontend", null));
        mvc.perform(put("/api/articles/" + id).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(other.getId(), List.of(springTag.getId()))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.category.id").value(other.getId()))
                .andExpect(jsonPath("$.tags", hasSize(1))).andExpect(jsonPath("$.tags[0].id").value(springTag.getId()));
        mvc.perform(get("/api/articles/" + id)).andExpect(status().isOk())
                .andExpect(jsonPath("$.category.id").value(other.getId())).andExpect(jsonPath("$.tags", hasSize(1)));
        mvc.perform(put("/api/articles/" + id).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(null, List.of())))
                .andExpect(status().isOk()).andExpect(jsonPath("$.category").doesNotExist()).andExpect(jsonPath("$.tags", hasSize(0)));
        mvc.perform(put("/api/articles/" + id).header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON).content(body(category.getId(), List.of(javaTag.getId()))))
                .andExpect(status().isOk());
        mvc.perform(delete("/api/articles/" + id).header("Authorization", "Bearer " + token)).andExpect(status().isNoContent());
        assertThat(jdbc.queryForObject("select count(*) from dbo.jecblog_article_tags", Integer.class)).isZero();
        assertThat(categories.count()).isEqualTo(2);
        assertThat(tags.count()).isEqualTo(2);
    }

    @Test
    void missingBindingsReturn404AndRollbackUpdate() throws Exception {
        long id = create().get("id").asLong();
        for (String invalid : List.of(body(Long.MAX_VALUE, List.of()), body(category.getId(), List.of(Long.MAX_VALUE)))) {
            mvc.perform(post("/api/articles").header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content(invalid)).andExpect(status().isNotFound());
            mvc.perform(put("/api/articles/" + id).header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content(invalid.replace("Article", "Changed")))
                    .andExpect(status().isNotFound());
        }
        assertThat(articles.count()).isEqualTo(1);
        mvc.perform(get("/api/articles/" + id)).andExpect(jsonPath("$.title").value("Article"))
                .andExpect(jsonPath("$.category.id").value(category.getId())).andExpect(jsonPath("$.tags", hasSize(2)));
    }

    @Test
    void invalidBindingIdsReturn400() throws Exception {
        for (String invalid : List.of(body(0L, List.of()), body(null, List.of(-1L)),
                body(null, Arrays.asList((Long) null)), body(null, Collections.nCopies(21, javaTag.getId())))) {
            mvc.perform(post("/api/articles").header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content(invalid)).andExpect(status().isBadRequest());
        }
        assertThat(articles.count()).isZero();
    }

    @Test
    void managementAndOtherAuthorsChangesAreForbidden() throws Exception {
        long id = create().get("id").asLong();
        String other = login("other@example.com");
        mvc.perform(put("/api/articles/" + id).header("Authorization", "Bearer " + other)
                .contentType(MediaType.APPLICATION_JSON).content(body(null, List.of()))).andExpect(status().isForbidden());
        for (String path : List.of("/api/categories", "/api/tags")) {
            if (path.equals("/api/categories")) mvc.perform(post(path).header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
            mvc.perform(put(path + "/1").header("Authorization", "Bearer " + token)
                    .contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isForbidden());
            mvc.perform(delete(path + "/1").header("Authorization", "Bearer " + token)).andExpect(status().isForbidden());
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}")).andExpect(status().isUnauthorized());
        }
    }

    @Test
    void uniqueNamesAndSlugsAreEnforcedForBothEntities() {
        assertThatThrownBy(() -> categories.saveAndFlush(new Category("Backend", "other", null)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> categories.saveAndFlush(new Category("Other", "backend", null)))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> tags.saveAndFlush(new Tag("Java", "other")))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThatThrownBy(() -> tags.saveAndFlush(new Tag("Other", "java")))
                .isInstanceOf(org.springframework.dao.DataIntegrityViolationException.class);
        assertThat(categories.count()).isEqualTo(1);
        assertThat(tags.count()).isEqualTo(2);
    }

    @Test
    void slugsAreNormalizedAndRejectUrlUnsafeCharacters() {
        Tag normalized = tags.saveAndFlush(new Tag("Safe", " SAFE-slug "));
        assertThat(normalized.getSlug()).isEqualTo("safe-slug");
        assertThatThrownBy(() -> tags.saveAndFlush(new Tag("Unsafe", "bad/slug")))
                .isInstanceOf(jakarta.validation.ConstraintViolationException.class);
        assertThatThrownBy(() -> categories.saveAndFlush(new Category("Unsafe", "bad slug", null)))
                .isInstanceOf(jakarta.validation.ConstraintViolationException.class);
    }
}
