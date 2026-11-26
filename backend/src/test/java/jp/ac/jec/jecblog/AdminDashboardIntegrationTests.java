package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.ObjectMapper;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import jp.ac.jec.jecblog.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:dashboard_test;DB_CLOSE_DELAY=-1;INIT=CREATE SCHEMA IF NOT EXISTS dbo")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AdminDashboardIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired ArticleRepository articles;
    @Autowired CommentRepository comments;
    @Autowired CategoryRepository categories;
    @Autowired TagRepository tags;
    @Autowired AdminDashboardService service;
    @Autowired JwtService jwt;
    @Autowired JdbcTemplate jdbc;
    @Autowired jakarta.persistence.EntityManager em;
    User user(String name) { return users.saveAndFlush(new User(name + "@example.test", "test-only-unused-hash", name)); }
    String admin(User u) {
        jdbc.update("update dbo.jecblog_users set role='ADMIN' where id=?", u.getId());
        em.refresh(u); return jwt.issue(u);
    }
    @Test void guestAndUserCannotReadDashboard() throws Exception {
        mvc.perform(get("/api/admin/dashboard")).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + jwt.issue(user("ordinary"))))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }
    @Test void entirelyEmptyDatabaseReturnsZerosAndEmptyLists() {
        var result = service.get();
        assertThat(result.totalUsers()).isZero(); assertThat(result.totalArticles()).isZero();
        assertThat(result.publishedArticles()).isZero(); assertThat(result.draftArticles()).isZero();
        assertThat(result.totalComments()).isZero(); assertThat(result.totalCategories()).isZero(); assertThat(result.totalTags()).isZero();
        assertThat(result.recentArticles()).isEmpty(); assertThat(result.recentUsers()).isEmpty();
    }
    @Test void adminApiCountsStatusesIncludesHiddenRepliesAndOmitsSecrets() throws Exception {
        var owner = user("admin"); String token = admin(owner);
        var published = articles.saveAndFlush(new Article("Public", "Private body not in overview", ArticleStatus.PUBLISHED, owner));
        articles.saveAndFlush(new Article("Draft", "Draft body", ArticleStatus.DRAFT, owner));
        var parent = comments.saveAndFlush(new Comment(published, owner, null, "Parent")); parent.hide(); comments.saveAndFlush(parent);
        comments.saveAndFlush(new Comment(published, owner, parent, "Reply"));
        categories.saveAndFlush(new Category("Category", "category", null)); tags.saveAndFlush(new Tag("Tag", "tag"));
        var response = mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalUsers").value(1))
                .andExpect(jsonPath("$.totalArticles").value(2)).andExpect(jsonPath("$.publishedArticles").value(1))
                .andExpect(jsonPath("$.draftArticles").value(1)).andExpect(jsonPath("$.totalComments").value(2))
                .andExpect(jsonPath("$.totalCategories").value(1)).andExpect(jsonPath("$.totalTags").value(1))
                .andReturn().getResponse().getContentAsString();
        assertThat(response).doesNotContain("password", "email", "accessToken", "Private body", "Draft body", "DB_URL");
    }
    @Test void latestFiveAreSortedByCreationTimeThenId() {
        var older = user("older");
        jdbc.update("update dbo.jecblog_users set created_at=TIMESTAMP '2020-01-01 00:00:00' where id=?", older.getId());
        var expectedUsers = new java.util.ArrayList<Long>(); var expectedArticles = new java.util.ArrayList<Long>();
        for(int i=0;i<7;i++) {
            var u = user("new" + i); expectedUsers.add(u.getId());
            jdbc.update("update dbo.jecblog_users set created_at=TIMESTAMP '2026-01-01 00:00:00' where id=?", u.getId());
            var a = articles.saveAndFlush(new Article("Title " + i, "Body", i % 2 == 0 ? ArticleStatus.DRAFT : ArticleStatus.PUBLISHED, older));
            expectedArticles.add(a.getId());
            jdbc.update("update dbo.jecblog_articles set created_at=TIMESTAMP '2026-01-01 00:00:00' where id=?", a.getId());
        }
        var lateIdOldArticle = articles.saveAndFlush(new Article("Old", "Body", ArticleStatus.PUBLISHED, older));
        jdbc.update("update dbo.jecblog_articles set created_at=TIMESTAMP '2020-01-01 00:00:00' where id=?", lateIdOldArticle.getId());
        java.util.Collections.reverse(expectedUsers); java.util.Collections.reverse(expectedArticles);
        var result = service.get();
        assertThat(result.recentUsers()).extracting(u -> u.id()).containsExactlyElementsOf(expectedUsers.subList(0,5));
        assertThat(result.recentArticles()).extracting(a -> a.id()).containsExactlyElementsOf(expectedArticles.subList(0,5));
    }
    @Test void revokedAdminTokenCannotReadDashboard() throws Exception {
        var u = user("revoked"); String token = admin(u);
        jdbc.update("update dbo.jecblog_users set role='USER' where id=?",u.getId()); em.clear();
        mvc.perform(get("/api/admin/dashboard").header("Authorization", "Bearer " + token)).andExpect(status().isUnauthorized());
    }
}
