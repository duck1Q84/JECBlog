package jp.ac.jec.jecblog.dto;

import java.time.LocalDateTime;
import java.util.List;

// since is null for the all-time period. Times are UTC, like other API timestamps.
public record ArticleRankingResponse(String period, LocalDateTime since, LocalDateTime asOf, List<Entry> items) {
    public record Entry(int rank, long score, long viewCount, long likeCount, long commentCount,
                        ArticleResponse article) {}
}
