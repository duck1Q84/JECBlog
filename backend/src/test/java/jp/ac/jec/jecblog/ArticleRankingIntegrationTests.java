package jp.ac.jec.jecblog;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import jp.ac.jec.jecblog.dto.ArticleRankingResponse;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import jp.ac.jec.jecblog.service.ArticleRankingService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ArticleRankingIntegrationTests {
    @Autowired MockMvc mvc;
    @Autowired ArticleRepository articles;
    @Autowired UserRepository users;
    @Autowired CategoryRepository categories;
    @Autowired TagRepository tags;
    @Autowired LikeRepository likes;
    @Autowired CommentRepository comments;
    @Autowired ArticleViewRepository views;
    @Autowired PasswordEncoder encoder;
    @Autowired JdbcTemplate jdbc;
    @Autowired ArticleRankingService ranking;
    User alice, bob;
    Category backend;
    Tag javaTag;

    @BeforeEach
    void prepare() {
        alice = users.saveAndFlush(new User("rank-alice@example.com", encoder.encode("RankPass123!"), "Alice"));
        bob = users.saveAndFlush(new User("rank-bob@example.com", encoder.encode("RankPass123!"), "Bob"));
        backend = categories.saveAndFlush(new Category("Ranking Backend", "ranking-backend", null));
        javaTag = tags.saveAndFlush(new Tag("RankingJava", "ranking-java"));
    }

    Article article(String title, ArticleStatus status) {
        Article value = new Article(title, "ranking body", status, alice);
        value.classify(backend, new LinkedHashSet<>(Set.of(javaTag)));
        return articles.saveAndFlush(value);
    }

    void view(Article article, int count) {
        for (int i = 0; i < count; i++) views.saveAndFlush(new ArticleView(article));
    }

    void viewAt(Article article, LocalDateTime at) {
        view(article, 1);
        jdbc.update("update dbo.jecblog_article_views set created_at = ? where article_id = ?", at, article.getId());
    }

    List<Long> ids(ArticleRankingResponse response) {
        return response.items().stream().map(item -> item.article().id()).toList();
    }

    @Test
    void guestGetsWeightedWeeklyTopListWithCountsAndNoInactiveArticles() throws Exception {
        Article commented = article("commented", ArticleStatus.PUBLISHED);
        Article liked = article("liked", ArticleStatus.PUBLISHED);
        Article viewed = article("viewed", ArticleStatus.PUBLISHED);
        article("quiet", ArticleStatus.PUBLISHED);
        Article draft = article("draft", ArticleStatus.DRAFT);
        Article removed = article("removed", ArticleStatus.PUBLISHED);
        comments.saveAndFlush(new Comment(commented, bob, null, "visible"));
        Comment hidden = new Comment(commented, bob, null, "deleted by user");
        hidden.hide();
        comments.saveAndFlush(hidden);
        Comment adminHidden = new Comment(commented, bob, null, "hidden by admin");
        adminHidden.setAdminHidden(true);
        comments.saveAndFlush(adminHidden);
        likes.saveAndFlush(new Like(bob, liked));
        view(liked, 1);
        view(viewed, 2);
        view(draft, 10);
        view(removed, 10);
        removed.adminDelete();
        articles.saveAndFlush(removed);

        mvc.perform(get("/api/articles/ranking")).andExpect(status().isOk())
            .andExpect(jsonPath("$.period").value("week"))
            .andExpect(jsonPath("$.since").isNotEmpty())
            .andExpect(jsonPath("$.items[*].article.id", contains(commented.getId().intValue(),
                liked.getId().intValue(), viewed.getId().intValue())))
            .andExpect(jsonPath("$.items[*].rank", contains(1, 2, 3)))
            .andExpect(jsonPath("$.items[0].score").value(5))
            .andExpect(jsonPath("$.items[0].commentCount").value(1))
            .andExpect(jsonPath("$.items[1].score").value(4))
            .andExpect(jsonPath("$.items[1].likeCount").value(1))
            .andExpect(jsonPath("$.items[1].viewCount").value(1))
            .andExpect(jsonPath("$.items[2].score").value(2))
            .andExpect(jsonPath("$.items[0].article.author.displayName").value("Alice"))
            .andExpect(jsonPath("$.items[0].article.author.passwordHash").doesNotExist())
            .andExpect(jsonPath("$.items[0].article.category.slug").value("ranking-backend"))
            .andExpect(jsonPath("$.items[0].article.tags[0].slug").value("ranking-java"));

        // Recalculated on every request: new activity changes the order immediately.
        likes.saveAndFlush(new Like(alice, viewed));
        likes.saveAndFlush(new Like(bob, viewed));
        mvc.perform(get("/api/articles/ranking").param("period", "week")).andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].article.id").value(viewed.getId()))
            .andExpect(jsonPath("$.items[0].score").value(8));
    }

    @Test
    void periodsCountEventsByTimeWithInclusiveLowerBoundAndNoFutureEvents() {
        LocalDateTime now = LocalDateTime.of(2030, 1, 31, 12, 0);
        Article weekEdge = article("week edge", ArticleStatus.PUBLISHED);
        Article beforeWeek = article("before week", ArticleStatus.PUBLISHED);
        Article beforeMonth = article("before month", ArticleStatus.PUBLISHED);
        Article future = article("future", ArticleStatus.PUBLISHED);
        viewAt(weekEdge, now.minusDays(7));
        viewAt(beforeWeek, now.minusDays(7).minusSeconds(1));
        viewAt(beforeMonth, now.minusDays(30).minusSeconds(1));
        viewAt(future, now.plusSeconds(1));

        ArticleRankingResponse week = ranking.ranking("week", now);
        assertThat(week.since()).isEqualTo(now.minusDays(7));
        assertThat(ids(week)).containsExactly(weekEdge.getId());
        // Equal scores: newer article first (same tie-break as the TOP popular sort).
        assertThat(ids(ranking.ranking("month", now))).containsExactly(beforeWeek.getId(), weekEdge.getId());
        ArticleRankingResponse all = ranking.ranking("all", now);
        assertThat(all.since()).isNull();
        assertThat(ids(all)).containsExactly(beforeMonth.getId(), beforeWeek.getId(), weekEdge.getId());
    }

    @Test
    void returnsAtMostTenArticlesAndBreaksTiesByNewestArticle() {
        LocalDateTime base = LocalDateTime.of(2029, 1, 1, 0, 0);
        List<Article> created = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            Article value = article("tie " + i, ArticleStatus.PUBLISHED);
            jdbc.update("update dbo.jecblog_articles set created_at = ? where id = ?", base.plusMinutes(i), value.getId());
            view(value, 1);
            created.add(value);
        }
        articles.flush();
        ArticleRankingResponse response = ranking.ranking("all");
        assertThat(response.items()).hasSize(10);
        assertThat(response.items()).extracting(ArticleRankingResponse.Entry::rank)
            .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        assertThat(ids(response)).first().isEqualTo(created.get(11).getId());
        assertThat(ids(response)).last().isEqualTo(created.get(2).getId());
    }

    @Test
    void emptyRankingAndInvalidPeriods() throws Exception {
        article("no activity", ArticleStatus.PUBLISHED);
        mvc.perform(get("/api/articles/ranking").param("period", "month")).andExpect(status().isOk())
            .andExpect(jsonPath("$.items", hasSize(0)));
        for (String period : List.of("year", "WEEK", "7")) {
            mvc.perform(get("/api/articles/ranking").param("period", period))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.trace").doesNotExist());
        }
    }
}
