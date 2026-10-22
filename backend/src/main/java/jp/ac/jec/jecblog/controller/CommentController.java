package jp.ac.jec.jecblog.controller;

import jakarta.validation.Valid;
import java.util.List;
import jp.ac.jec.jecblog.dto.*;
import jp.ac.jec.jecblog.service.CommentService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class CommentController {
    private final CommentService comments;

    @GetMapping("/articles/{articleId}/comments")
    public List<CommentResponse> list(@PathVariable Long articleId, @AuthenticationPrincipal Jwt jwt) {
        return comments.list(articleId, jwt == null ? null : Long.valueOf(jwt.getSubject()));
    }

    @PostMapping("/articles/{articleId}/comments")
    @ResponseStatus(HttpStatus.CREATED)
    public CommentResponse create(@PathVariable Long articleId, @Valid @RequestBody CommentRequest request,
                                  @AuthenticationPrincipal Jwt jwt) {
        return comments.create(articleId, Long.valueOf(jwt.getSubject()), request);
    }

    @DeleteMapping("/comments/{commentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long commentId, @AuthenticationPrincipal Jwt jwt) {
        comments.delete(commentId, Long.valueOf(jwt.getSubject()));
    }
}
