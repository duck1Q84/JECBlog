package jp.ac.jec.jecblog.dto;

import java.time.LocalDateTime;
import java.util.List;
import jp.ac.jec.jecblog.entity.ArticleStatus;
import jp.ac.jec.jecblog.entity.Role;

public record DashboardResponse(long totalUsers, long totalArticles, long publishedArticles,
        long draftArticles, long totalComments, long totalCategories, long totalTags,
        List<RecentArticle> recentArticles, List<RecentUser> recentUsers) {
    public record RecentArticle(Long id, String title, String authorDisplayName, ArticleStatus status, LocalDateTime createdAt) {}
    public record RecentUser(Long id, String displayName, Role role, LocalDateTime createdAt) {}
}
