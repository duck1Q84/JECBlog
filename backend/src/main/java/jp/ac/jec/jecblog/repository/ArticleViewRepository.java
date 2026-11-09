package jp.ac.jec.jecblog.repository;

import jp.ac.jec.jecblog.entity.ArticleView;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArticleViewRepository extends JpaRepository<ArticleView, Long> {
    long countByArticleId(Long articleId);
}
