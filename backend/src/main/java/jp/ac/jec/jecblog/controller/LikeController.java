package jp.ac.jec.jecblog.controller;

import jp.ac.jec.jecblog.dto.LikeCountResponse;
import jp.ac.jec.jecblog.service.LikeService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/articles/{articleId}/likes")
@RequiredArgsConstructor
public class LikeController {
    private final LikeService likes;

    @PostMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void like(@PathVariable Long articleId, @AuthenticationPrincipal Jwt jwt) {
        likes.like(articleId, Long.valueOf(jwt.getSubject()));
    }

    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlike(@PathVariable Long articleId, @AuthenticationPrincipal Jwt jwt) {
        likes.unlike(articleId, Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/me")
    public jp.ac.jec.jecblog.dto.LikeStatusResponse mine(@PathVariable Long articleId, @AuthenticationPrincipal Jwt jwt) {
        return likes.mine(articleId, Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/count")
    public LikeCountResponse count(@PathVariable Long articleId, @AuthenticationPrincipal Jwt jwt) {
        return likes.count(articleId, jwt == null ? null : Long.valueOf(jwt.getSubject()));
    }
}
