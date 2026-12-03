package jp.ac.jec.jecblog.controller;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import jp.ac.jec.jecblog.dto.ArticleRequest;
import jp.ac.jec.jecblog.dto.ArticleResponse;
import jp.ac.jec.jecblog.service.ArticleService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/articles")
@RequiredArgsConstructor
public class ArticleController {
    private final ArticleService articleService;
    private final jp.ac.jec.jecblog.service.ArticleRankingService rankingService;

    @GetMapping
    public List<ArticleResponse> list(@AuthenticationPrincipal Jwt jwt) {
        return articleService.list(userId(jwt));
    }

    @GetMapping("/search")
    public jp.ac.jec.jecblog.dto.ArticleSearchResponse search(
            @RequestParam(required = false) String q, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(defaultValue = "false") boolean publicOnly,
            @RequestParam(required = false) String category,
            @RequestParam(name = "tag", required = false) List<String> tags,
            @RequestParam(defaultValue = "newest") String sort, @AuthenticationPrincipal Jwt jwt) {
        if (publicOnly) return articleService.browse(q, category, tags, sort, page, size);
        if (category != null || tags != null || !"newest".equals(sort)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Filters require publicOnly=true");
        }
        return articleService.search(q, page, size, userId(jwt));
    }

    @GetMapping("/ranking")
    public jp.ac.jec.jecblog.dto.ArticleRankingResponse ranking(@RequestParam(defaultValue = "week") String period) {
        return rankingService.ranking(period);
    }

    @GetMapping("/{id}")
    public ArticleResponse get(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        return articleService.getAndRecordView(id, userId(jwt));
    }

    @PostMapping
    public ResponseEntity<ArticleResponse> create(@Valid @RequestBody ArticleRequest request,
                                                   @AuthenticationPrincipal Jwt jwt) {
        ArticleResponse article = articleService.create(request, userId(jwt));
        return ResponseEntity.created(URI.create("/api/articles/" + article.id())).body(article);
    }

    @PutMapping("/{id}")
    public ArticleResponse update(@PathVariable Long id, @Valid @RequestBody ArticleRequest request,
                                  @AuthenticationPrincipal Jwt jwt) {
        return articleService.update(id, request, userId(jwt));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id, @AuthenticationPrincipal Jwt jwt) {
        articleService.delete(id, userId(jwt));
    }

    private Long userId(Jwt jwt) {
        return jwt == null ? null : Long.valueOf(jwt.getSubject());
    }
}
