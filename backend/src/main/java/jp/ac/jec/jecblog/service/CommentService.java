package jp.ac.jec.jecblog.service;

import java.util.List;
import jp.ac.jec.jecblog.dto.*;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.exception.*;
import jp.ac.jec.jecblog.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CommentService {
    private final CommentRepository comments;
    private final ArticleRepository articles;
    private final UserRepository users;
    private final ArticleService articleService;
    @jakarta.persistence.PersistenceContext
    private jakarta.persistence.EntityManager entityManager;

    public List<CommentResponse> list(Long articleId, Long viewerId) {
        articleService.get(articleId, viewerId);
        return comments.findByArticleIdOrderByCreatedAtAscIdAsc(articleId)
                .stream().map(CommentResponse::from).toList();
    }

    @Transactional
    public CommentResponse create(Long articleId, Long userId, CommentRequest request) {
        User user = currentUser(userId);
        Article article = articles.findByIdForUpdate(articleId).orElseThrow(ArticleNotFoundException::new);
        articleService.get(articleId, userId);
        Comment parent = request.parentCommentId() == null ? null
                : comments.findByIdAndArticleId(request.parentCommentId(), articleId)
                        .orElseThrow(CommentNotFoundException::new);
        if (parent != null && (parent.isHidden() || parent.getAdminHiddenAt() != null)) throw new CommentNotFoundException();
        // Parents must already exist; neither the generated ID nor parent is writable later.
        Comment comment = new Comment(article, user, parent, request.content());
        return CommentResponse.from(comments.saveAndFlush(comment));
    }

    @Transactional
    public void delete(Long commentId, Long userId) {
        currentUser(userId);
        Comment comment = comments.findById(commentId).orElseThrow(CommentNotFoundException::new);
        if (!comment.getUser().getId().equals(userId)) {
            throw new AccessDeniedException("Only the author may delete this comment");
        }
        var lockedArticle = articles.findByIdForUpdate(comment.getArticle().getId()).orElseThrow(CommentNotFoundException::new);
        if (lockedArticle.getAdminDeletedAt()!=null) throw new CommentNotFoundException();
        // Refresh after the article lock so concurrent deletions observe the committed hidden flag.
        entityManager.refresh(comment);
        if (comment.isHidden()) throw new CommentNotFoundException();
        comment.hide();
        comments.saveAndFlush(comment);
    }

    private User currentUser(Long id) {
        if (id == null) throw new BadCredentialsException("Authentication required");
        return users.findById(id).orElseThrow(() -> new BadCredentialsException("Authentication required"));
    }
}
