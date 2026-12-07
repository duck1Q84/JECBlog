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
    private final jp.ac.jec.jecblog.repository.ArticleViewRepository views;
    private final jp.ac.jec.jecblog.repository.LikeRepository likes;
    private final jp.ac.jec.jecblog.repository.CommentRepository comments;
    private final jp.ac.jec.jecblog.repository.CategoryRepository categories;
    private final jp.ac.jec.jecblog.repository.TagRepository tags;

    private void classify(Article article, ArticleRequest request) {
        // Lock order for every article write: article row -> category row -> tag rows.
        Category category = request.categoryId() == null ? null : categories.lockById(request.categoryId())
                .orElseThrow(() -> new jp.ac.jec.jecblog.exception.ClassificationNotFoundException(
                        "CATEGORY_NOT_FOUND", "Category not found"));
        var ids = new java.util.LinkedHashSet<>(request.tagIds());
        var found = ids.isEmpty() ? List.<jp.ac.jec.jecblog.entity.Tag>of() : tags.lockAllByIds(ids);
        if (found.size() != ids.size()) {
            throw new jp.ac.jec.jecblog.exception.ClassificationNotFoundException("TAG_NOT_FOUND", "Tag not found");
        }
        article.classify(category, new java.util.LinkedHashSet<>(found));
    }

    public List<ArticleResponse> list(Long viewerId) {
        return articleRepository.findVisible(ArticleStatus.PUBLISHED, viewerId)
                .stream().map(ArticleResponse::from).toList();
    }

    public jp.ac.jec.jecblog.dto.ArticleSearchResponse search(String keyword, int page, int size, Long viewerId) {
        String query = keyword == null ? "" : keyword.strip();
        if (query.isBlank() || query.length() > 200 || page < 0 || size < 1 || size > 100
                || (long) page * size > Integer.MAX_VALUE) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid search parameters");
        }
        String pattern = "%" + query.replace("!", "!!").replace("%", "!%")
                .replace("_", "!_").replace("[", "![") + "%";
        var result = articleRepository.searchVisible(pattern, ArticleStatus.PUBLISHED, viewerId,
                org.springframework.data.domain.PageRequest.of(page, size));
        return new jp.ac.jec.jecblog.dto.ArticleSearchResponse(
                result.getContent().stream().map(ArticleResponse::from).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    public jp.ac.jec.jecblog.dto.ArticleSearchResponse browse(String keyword, String category,
            List<String> tagSlugs, String sort, int page, int size) {
        String query = keyword == null ? "" : keyword.strip();
        String categorySlug = category == null || category.isBlank() ? null : category.strip();
        var selectedTags = tagSlugs == null ? List.<String>of()
                : tagSlugs.stream().map(String::strip).distinct().toList();
        if (query.length() > 200 || page < 0 || size < 1 || size > 100
                || (long) page * size > Integer.MAX_VALUE
                || !List.of("newest", "popular").contains(sort)
                || (categorySlug != null && !categorySlug.matches("[a-z0-9]+(?:-[a-z0-9]+)*"))
                || (categorySlug != null && categorySlug.length() > 100)
                || selectedTags.size() > 30
                || selectedTags.stream().anyMatch(t -> t.length() > 100 || !t.matches("[a-z0-9]+(?:-[a-z0-9]+)*"))) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid browse parameters");
        }
        var result = articleRepository.browsePublished(query, categorySlug, selectedTags, sort,
                org.springframework.data.domain.PageRequest.of(page, size), java.time.LocalDateTime.now(java.time.ZoneOffset.UTC));
        return new jp.ac.jec.jecblog.dto.ArticleSearchResponse(
                result.getContent().stream().map(ArticleResponse::from).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    public jp.ac.jec.jecblog.dto.ArticleSearchResponse mine(Long userId, int page, int size) {
        currentUser(userId);
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid pagination");
        }
        var result = articleRepository.findByAuthorIdOrderByCreatedAtDescIdDesc(userId,
                org.springframework.data.domain.PageRequest.of(page, size));
        return new jp.ac.jec.jecblog.dto.ArticleSearchResponse(
                result.getContent().stream().map(ArticleResponse::from).toList(),
                page, size, result.getTotalElements(), result.getTotalPages());
    }

    public ArticleResponse get(Long id, Long viewerId) {
        Article article = find(id);
        if (article.getStatus() != ArticleStatus.PUBLISHED && !article.getAuthor().getId().equals(viewerId)) {
            // Do not reveal another user's draft.
            throw new ArticleNotFoundException();
        }
        return ArticleResponse.from(article);
    }

    // Only the detail controller calls this method. Other services reuse read-only get().
    @Transactional
    public ArticleResponse getAndRecordView(Long id, Long viewerId) {
        articleRepository.findByIdForUpdate(id).orElseThrow(ArticleNotFoundException::new);
        ArticleResponse response = get(id, viewerId);
        if (response.status() == ArticleStatus.PUBLISHED) {
            views.save(new ArticleView(articleRepository.getReferenceById(id)));
        }
        return response;
    }

    @Transactional
    public ArticleResponse create(ArticleRequest request, Long currentUserId) {
        User author = currentUser(currentUserId);
        Article article = new Article(request.title(), request.content(), request.status(), author);
        classify(article, request);
        article.setCoverImageUrl(request.coverImageUrl());
        return ArticleResponse.from(articleRepository.saveAndFlush(article));
    }

    @Transactional
    public ArticleResponse update(Long id, ArticleRequest request, Long currentUserId) {
        currentUser(currentUserId);
        Article article = articleRepository.findByIdForUpdate(id).orElseThrow(ArticleNotFoundException::new);
        requireActive(article);
        requireOwner(article, currentUserId);
        article.update(request.title(), request.content(), request.status());
        article.setCoverImageUrl(request.coverImageUrl());
        classify(article, request);
        return ArticleResponse.from(articleRepository.saveAndFlush(article));
    }

    @Transactional
    public void delete(Long id, Long currentUserId) {
        currentUser(currentUserId);
        Article article = articleRepository.findByIdForUpdate(id).orElseThrow(ArticleNotFoundException::new);
        requireActive(article);
        requireOwner(article, currentUserId);
        comments.detachParentsForArticle(id);
        comments.deleteForArticle(id);
        likes.deleteForArticle(id);
        articleRepository.delete(article);
    }

    private Article find(Long id) {
        Article article = articleRepository.findById(id).orElseThrow(ArticleNotFoundException::new);
        requireActive(article);
        return article;
    }

    private void requireActive(Article article) { if (article.getAdminDeletedAt()!=null) throw new ArticleNotFoundException(); }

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
