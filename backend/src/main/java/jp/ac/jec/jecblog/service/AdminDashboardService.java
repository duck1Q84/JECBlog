package jp.ac.jec.jecblog.service;

import jp.ac.jec.jecblog.dto.DashboardResponse;
import jp.ac.jec.jecblog.entity.ArticleStatus;
import jp.ac.jec.jecblog.repository.AdminDashboardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminDashboardService {
    private final AdminDashboardRepository repository;
    public DashboardResponse get() {
        return new DashboardResponse(repository.totalUsers(), repository.totalArticles(),
                repository.articlesByStatus(ArticleStatus.PUBLISHED), repository.articlesByStatus(ArticleStatus.DRAFT),
                repository.totalComments(), repository.totalCategories(), repository.totalTags(),
                repository.recentArticles(PageRequest.of(0, 5)).stream().map(a -> new DashboardResponse.RecentArticle(
                        a.getId(), a.getTitle(), a.getAuthorDisplayName(), a.getStatus(), a.getCreatedAt())).toList(),
                repository.recentUsers(PageRequest.of(0, 5)).stream().map(u -> new DashboardResponse.RecentUser(
                        u.getId(), u.getDisplayName(), u.getRole(), u.getCreatedAt())).toList());
    }
}
