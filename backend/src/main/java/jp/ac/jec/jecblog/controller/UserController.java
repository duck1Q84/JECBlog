package jp.ac.jec.jecblog.controller;

import jakarta.validation.Valid;
import jp.ac.jec.jecblog.dto.*;
import jp.ac.jec.jecblog.service.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/users/me")
@RequiredArgsConstructor
public class UserController {
    private final UserService users;
    private final ArticleService articles;

    @GetMapping
    public UserResponse profile(@AuthenticationPrincipal Jwt jwt) {
        return users.profile(Long.valueOf(jwt.getSubject()));
    }

    @PutMapping
    public UserResponse update(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody ProfileRequest request) {
        return users.updateProfile(Long.valueOf(jwt.getSubject()), request);
    }

    @GetMapping("/articles")
    public ArticleSearchResponse articles(@AuthenticationPrincipal Jwt jwt,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "10") int size) {
        return articles.mine(Long.valueOf(jwt.getSubject()), page, size);
    }
}
