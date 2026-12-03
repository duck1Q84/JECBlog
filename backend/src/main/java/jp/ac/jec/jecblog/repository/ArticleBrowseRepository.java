package jp.ac.jec.jecblog.repository;

import java.util.List;
import jp.ac.jec.jecblog.entity.Article;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface ArticleBrowseRepository {
    Page<Article> browsePublished(String keyword, String category, List<String> tags, String sort, Pageable page, java.time.LocalDateTime asOf);

    // since == null means no lower bound (all time). Ordered by score, then newest first.
    List<RankedArticle> rankPublished(java.time.LocalDateTime since, java.time.LocalDateTime asOf, int limit);
}
