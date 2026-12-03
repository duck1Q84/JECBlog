package jp.ac.jec.jecblog.repository;

import jp.ac.jec.jecblog.entity.Article;

// Read-only ranking row: the article (author/category/tags loaded) and its activity counts.
public record RankedArticle(Article article, long viewCount, long likeCount, long commentCount) {
    public long score() {
        return viewCount + 3 * likeCount + 5 * commentCount;
    }
}
