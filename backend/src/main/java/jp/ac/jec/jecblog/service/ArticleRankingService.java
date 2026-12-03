package jp.ac.jec.jecblog.service;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.stream.IntStream;
import jp.ac.jec.jecblog.dto.ArticleRankingResponse;
import jp.ac.jec.jecblog.dto.ArticleResponse;
import jp.ac.jec.jecblog.repository.ArticleRepository;
import jp.ac.jec.jecblog.repository.RankedArticle;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

// Public top-10 ranking of published articles, recalculated on every request (no stored snapshots).
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArticleRankingService {
    static final int LIMIT = 10;
    private final ArticleRepository articles;

    public ArticleRankingResponse ranking(String period) {
        return ranking(period, LocalDateTime.now(ZoneOffset.UTC));
    }

    public ArticleRankingResponse ranking(String period, LocalDateTime asOf) {
        LocalDateTime since = switch (period == null ? "" : period) {
            case "week" -> asOf.minusDays(7);
            case "month" -> asOf.minusDays(30);
            case "all" -> null;
            default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid ranking period");
        };
        // Articles without any activity in the period are not ranked.
        var ranked = articles.rankPublished(since, asOf, LIMIT).stream().filter(r -> r.score() > 0).toList();
        var items = IntStream.range(0, ranked.size()).mapToObj(i -> entry(i + 1, ranked.get(i))).toList();
        return new ArticleRankingResponse(period, since, asOf, items);
    }

    private static ArticleRankingResponse.Entry entry(int rank, RankedArticle row) {
        return new ArticleRankingResponse.Entry(rank, row.score(), row.viewCount(), row.likeCount(),
                row.commentCount(), ArticleResponse.from(row.article()));
    }
}
