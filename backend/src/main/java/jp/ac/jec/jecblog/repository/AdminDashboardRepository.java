package jp.ac.jec.jecblog.repository;

import java.time.LocalDateTime;
import java.util.List;
import jp.ac.jec.jecblog.entity.*;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

/** Read-only scalar projections: no entities, content, password hashes or collection fetches. */
public interface AdminDashboardRepository extends Repository<Article, Long> {
    @Query("select count(u) from User u") long totalUsers();
    @Query("select count(a) from Article a where a.adminDeletedAt is null") long totalArticles();
    @Query("select count(a) from Article a where a.adminDeletedAt is null and a.status = :status") long articlesByStatus(ArticleStatus status);
    @Query("select count(c) from Comment c") long totalComments();
    @Query("select count(c) from Category c") long totalCategories();
    @Query("select count(t) from Tag t") long totalTags();
    interface RecentArticle {
        Long getId(); String getTitle(); String getAuthorDisplayName();
        ArticleStatus getStatus(); LocalDateTime getCreatedAt();
    }
    interface RecentUser {
        Long getId(); String getDisplayName(); Role getRole(); LocalDateTime getCreatedAt();
    }
    @Query("select a.id as id, a.title as title, a.author.displayName as authorDisplayName, a.status as status, a.createdAt as createdAt from Article a where a.adminDeletedAt is null order by a.createdAt desc, a.id desc")
    List<RecentArticle> recentArticles(Pageable limit);
    @Query("select u.id as id, u.displayName as displayName, u.role as role, u.createdAt as createdAt from User u order by u.createdAt desc, u.id desc")
    List<RecentUser> recentUsers(Pageable limit);
}
