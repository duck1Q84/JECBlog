package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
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
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.jpa.properties.hibernate.query.fail_on_pagination_over_collection_fetch=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ArticleSearchIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired ArticleRepository articles;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;
    User author, other;
    String token;

    @BeforeEach
    void prepare() throws Exception {
        clean();
        author = users.saveAndFlush(new User("search@example.com", encoder.encode("SearchPass123!"), "Author"));
        other = users.saveAndFlush(new User("other-search@example.com", encoder.encode("SearchPass123!"), "Other"));
        token = mapper.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", author.getEmail(), "password", "SearchPass123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }

    @AfterEach
    void clean() { articles.deleteAll(); users.deleteAll(); }

    Article article(String title, String content, ArticleStatus status, User user) {
        return articles.saveAndFlush(new Article(title, content, status, user));
    }

    @Test
    void matchesTitleAndContentAndTrimsKeyword() throws Exception {
        article("spring title", "body", ArticleStatus.PUBLISHED, author);
        article("Other", "# spring content", ArticleStatus.PUBLISHED, other);
        article("Unrelated", "body", ArticleStatus.PUBLISHED, author);
        mvc.perform(get("/api/articles/search").param("q", "  spring  "))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.page").value(0)).andExpect(jsonPath("$.size").value(10))
                .andExpect(jsonPath("$.content[0].author.passwordHash").doesNotExist());
    }

    @Test
    void guestCannotSeeDraftsAndAuthorCanSeeOnlyOwnDrafts() throws Exception {
        long published = article("needle", "body", ArticleStatus.PUBLISHED, other).getId();
        long own = article("needle", "body", ArticleStatus.DRAFT, author).getId();
        article("needle", "body", ArticleStatus.DRAFT, other);
        article("unrelated", "body", ArticleStatus.PUBLISHED, author);
        mvc.perform(get("/api/articles/search").param("q", "needle"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(published));
        mvc.perform(get("/api/articles/search").param("q", "needle").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[*].id", contains((int) own, (int) published)));
    }

    @Test
    void noMatchesAndOutOfRangePageReturnEmptyContent() throws Exception {
        article("needle", "body", ArticleStatus.PUBLISHED, author);
        mvc.perform(get("/api/articles/search").param("q", "missing"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(0)).andExpect(jsonPath("$.totalPages").value(0));
        mvc.perform(get("/api/articles/search").param("q", "needle").param("page", "10"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(0)))
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void paginationIsOrderedAndCountsOnlyVisibleMatches() throws Exception {
        long first = article("needle 1", "body", ArticleStatus.PUBLISHED, author).getId();
        long second = article("needle 2", "body", ArticleStatus.PUBLISHED, author).getId();
        long third = article("needle 3", "body", ArticleStatus.PUBLISHED, author).getId();
        article("needle draft", "body", ArticleStatus.DRAFT, other);
        mvc.perform(get("/api/articles/search").param("q", "needle").param("size", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.content[*].id", contains((int) third, (int) second)));
        mvc.perform(get("/api/articles/search").param("q", "needle").param("page", "1").param("size", "2"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content", hasSize(1)))
                .andExpect(jsonPath("$.content[0].id").value(first));
    }

    @Test
    void missingBlankAndOversizedKeywordsReturn400() throws Exception {
        mvc.perform(get("/api/articles/search")).andExpect(status().isBadRequest());
        for (String q : new String[]{"", "   ", "\t\n", "a".repeat(201)}) {
            mvc.perform(get("/api/articles/search").param("q", q)).andExpect(status().isBadRequest());
        }
    }

    @Test
    void invalidPaginationAndTokenAreRejected() throws Exception {
        for (String[] pair : new String[][]{{"page", "-1"}, {"page", "abc"}, {"size", "0"}, {"size", "101"},
                {"size", "abc"}, {"page", "2147483647"}}) {
            mvc.perform(get("/api/articles/search").param("q", "needle").param(pair[0], pair[1]))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(get("/api/articles/search").param("q", "needle").header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void wildcardCharactersAndUnicodeAreLiteralText() throws Exception {
        article("100%_ [Java]", "日本語 spring", ArticleStatus.PUBLISHED, author);
        article("ordinary", "body", ArticleStatus.PUBLISHED, other);
        for (String q : new String[]{"%", "_", "[Java]", "日本語"}) {
            mvc.perform(get("/api/articles/search").param("q", q))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(1));
        }
    }
}
