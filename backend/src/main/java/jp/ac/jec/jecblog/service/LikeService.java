package jp.ac.jec.jecblog.service;

import jp.ac.jec.jecblog.dto.LikeCountResponse;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.exception.ArticleNotFoundException;
import jp.ac.jec.jecblog.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LikeService {
    private final LikeRepository likes;
    private final ArticleRepository articles;
    private final UserRepository users;
    private final ArticleService articleService;

    public LikeCountResponse count(Long articleId, Long viewerId) {
        articleService.get(articleId, viewerId);
        return new LikeCountResponse(likes.countByIdArticleId(articleId));
    }

    public jp.ac.jec.jecblog.dto.LikeStatusResponse mine(Long articleId, Long userId) {
        currentUser(userId);
        articleService.get(articleId, userId);
        return new jp.ac.jec.jecblog.dto.LikeStatusResponse(likes.existsById(new LikeId(userId, articleId)));
    }

    @Transactional
    public void like(Long articleId, Long userId) {
        User user = currentUser(userId);
        Article article = lockVisibleArticle(articleId, userId);
        LikeId id = new LikeId(userId, articleId);
        // The parent lock serializes like/unlike/delete even when this like row does not exist.
        if (!likes.existsById(id)) {
            likes.saveAndFlush(new Like(user, article));
        }
    }

    @Transactional
    public void unlike(Long articleId, Long userId) {
        currentUser(userId);
        lockVisibleArticle(articleId, userId);
        likes.findById(new LikeId(userId, articleId)).ifPresent(likes::delete);
    }

    private Article lockVisibleArticle(Long articleId, Long userId) {
        Article article = articles.findByIdForUpdate(articleId).orElseThrow(ArticleNotFoundException::new);
        // Reuse the existing visibility rule, including protection of other users' drafts.
        articleService.get(articleId, userId);
        return article;
    }

    private User currentUser(Long id) {
        if (id == null) throw new BadCredentialsException("Authentication required");
        return users.findById(id).orElseThrow(() -> new BadCredentialsException("Authentication required"));
    }
}
