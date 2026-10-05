package jp.ac.jec.jecblog.service;

import java.util.List;
import jp.ac.jec.jecblog.dto.ArticleRequest;
import jp.ac.jec.jecblog.dto.ArticleResponse;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.exception.ArticleNotFoundException;
import jp.ac.jec.jecblog.repository.ArticleRepository;
import jp.ac.jec.jecblog.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArticleService {
    private final ArticleRepository articleRepository;
    private final UserRepository userRepository;

    public List<ArticleResponse> list(Long viewerId) {
        return articleRepository.findVisible(ArticleStatus.PUBLISHED, viewerId)
                .stream().map(ArticleResponse::from).toList();
    }

    public ArticleResponse get(Long id, Long viewerId) {
        Article article = find(id);
        if (article.getStatus() != ArticleStatus.PUBLISHED && !article.getAuthor().getId().equals(viewerId)) {
            // Do not reveal another user's draft.
            throw new ArticleNotFoundException();
        }
        return ArticleResponse.from(article);
    }

    @Transactional
    public ArticleResponse create(ArticleRequest request, Long currentUserId) {
        User author = currentUser(currentUserId);
        Article article = new Article(request.title(), request.content(), request.status(), author);
        return ArticleResponse.from(articleRepository.saveAndFlush(article));
    }

    @Transactional
    public ArticleResponse update(Long id, ArticleRequest request, Long currentUserId) {
        currentUser(currentUserId);
        Article article = find(id);
        requireOwner(article, currentUserId);
        article.update(request.title(), request.content(), request.status());
        return ArticleResponse.from(articleRepository.saveAndFlush(article));
    }

    @Transactional
    public void delete(Long id, Long currentUserId) {
        currentUser(currentUserId);
        Article article = find(id);
        requireOwner(article, currentUserId);
        articleRepository.delete(article);
    }

    private Article find(Long id) {
        return articleRepository.findById(id).orElseThrow(ArticleNotFoundException::new);
    }

    private User currentUser(Long id) {
        if (id == null) {
            throw new BadCredentialsException("Authentication required");
        }
        return userRepository.findById(id).orElseThrow(() -> new BadCredentialsException("Authentication required"));
    }

    private void requireOwner(Article article, Long currentUserId) {
        if (!article.getAuthor().getId().equals(currentUserId)) {
            throw new AccessDeniedException("Only the author may modify this article");
        }
    }
}
