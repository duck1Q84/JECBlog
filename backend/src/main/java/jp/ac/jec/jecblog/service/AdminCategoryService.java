package jp.ac.jec.jecblog.service;

import java.util.HashSet;
import java.util.List;
import jp.ac.jec.jecblog.dto.AdminCategoryPage;
import jp.ac.jec.jecblog.dto.AdminCategoryRequest;
import jp.ac.jec.jecblog.dto.AdminCategoryResponse;
import jp.ac.jec.jecblog.entity.Category;
import jp.ac.jec.jecblog.exception.ClassificationConflictException;
import jp.ac.jec.jecblog.exception.ClassificationNotFoundException;
import jp.ac.jec.jecblog.repository.AdminCategoryRepository;
import jp.ac.jec.jecblog.repository.CategoryRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Admin category management: list, create, edit and delete. Deleting moves the category's articles to the
 * 「その他」 fallback category (created on demand), which itself cannot be deleted or renamed.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminCategoryService {
    public static final String FALLBACK_NAME = "その他";
    public static final String FALLBACK_SLUG = "other";
    static final String FALLBACK_DESCRIPTION = "削除されたカテゴリの記事の移動先";
    // SQL Server allows about 2100 parameters per statement.
    private static final int CHUNK = 1000;
    private final AdminCategoryRepository overview;
    private final CategoryRepository categories;

    public AdminCategoryPage list(String q, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE || q != null && q.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        var result = overview.search(likePattern(q),
                PageRequest.of(page, size, Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"))));
        return new AdminCategoryPage(result.getContent().stream().map(AdminCategoryService::marked).toList(),
                result.getTotalElements(), result.getTotalPages(), page, size);
    }

    public AdminCategoryResponse detail(long id) {
        validId(id);
        return overview.detail(id).map(AdminCategoryService::marked).orElseThrow(AdminCategoryService::notFound);
    }

    @Transactional
    public AdminCategoryResponse create(AdminCategoryRequest request) {
        ensureUnique(request, null);
        var category = new Category(request.name(), request.slug(), request.description());
        flushOrConflict(() -> categories.saveAndFlush(category));
        return detail(category.getId());
    }

    @Transactional
    public AdminCategoryResponse update(long id, AdminCategoryRequest request) {
        validId(id);
        var category = categories.findById(id).orElseThrow(AdminCategoryService::notFound);
        if (isFallback(category.getName()) && !isFallback(request.name())) throw protectedFallback();
        ensureUnique(request, id);
        category.update(request.name(), request.slug(), request.description());
        flushOrConflict(categories::flush);
        return detail(id);
    }

    /**
     * Lock order matches article saves (article rows, then the category row; see ArticleService.classify),
     * so an author editing one of these articles cannot deadlock with this delete. An article assigned to the
     * category after the article locks were taken makes the delete fail with 409; the admin can retry.
     */
    @Transactional
    public void delete(long id) {
        validId(id);
        var category = categories.findById(id).orElseThrow(AdminCategoryService::notFound);
        if (isFallback(category.getName())) throw protectedFallback();
        var locked = new HashSet<Long>();
        for (var part : chunks(overview.articleIds(id))) {
            overview.lockArticles(part).forEach(article -> locked.add(article.getId()));
        }
        overview.lockById(id).orElseThrow(AdminCategoryService::notFound);
        var moving = overview.articleIds(id);
        if (!locked.containsAll(moving)) throw new ClassificationConflictException("UPDATE_CONFLICT",
                "Articles were assigned to the category during the delete");
        if (!moving.isEmpty()) {
            var target = fallbackFor(id);
            for (var part : chunks(moving)) overview.moveArticles(part, target);
        }
        overview.deleteCategoryById(id);
    }

    private Category fallbackFor(long deletedId) {
        var all = categories.findAll();
        return all.stream().filter(c -> c.getId() != deletedId && isFallback(c.getName())).findFirst().orElseGet(() -> {
            if (all.stream().anyMatch(c -> c.getSlug().equals(FALLBACK_SLUG))) {
                throw new ClassificationConflictException("FALLBACK_SLUG_TAKEN",
                        "Slug 'other' is used by another category; the fallback category cannot be created");
            }
            var created = new Category(FALLBACK_NAME, FALLBACK_SLUG, FALLBACK_DESCRIPTION);
            flushOrConflict(() -> categories.saveAndFlush(created));
            return created;
        });
    }

    public static boolean isFallback(String name) {
        return name != null && TagNames.key(name).equals(TagNames.key(FALLBACK_NAME));
    }

    private static AdminCategoryResponse marked(AdminCategoryResponse response) {
        return response.withFallback(isFallback(response.name()));
    }

    private static ClassificationConflictException protectedFallback() {
        return new ClassificationConflictException("CATEGORY_PROTECTED",
                "The fallback category cannot be deleted or renamed");
    }

    private static List<List<Long>> chunks(List<Long> ids) {
        var parts = new java.util.ArrayList<List<Long>>();
        for (int i = 0; i < ids.size(); i += CHUNK) parts.add(ids.subList(i, Math.min(ids.size(), i + CHUNK)));
        return parts;
    }

    // Names compare like tags (NFKC, case-insensitive) so H2 and SQL Server collations behave the same.
    private void ensureUnique(AdminCategoryRequest request, Long exceptId) {
        var others = categories.findAll().stream().filter(c -> !c.getId().equals(exceptId)).toList();
        String key = TagNames.key(request.name());
        if (others.stream().anyMatch(c -> TagNames.key(c.getName()).equals(key))) {
            throw new ClassificationConflictException("CATEGORY_NAME_EXISTS");
        }
        if (others.stream().anyMatch(c -> c.getSlug().equals(request.slug()))) {
            throw new ClassificationConflictException("CATEGORY_SLUG_EXISTS");
        }
    }

    /** A concurrent admin can still win the unique constraint between the check and the insert. */
    private static void flushOrConflict(Runnable write) {
        try {
            write.run();
        } catch (DataIntegrityViolationException exception) {
            throw new ClassificationConflictException("UPDATE_CONFLICT");
        }
    }

    private static String likePattern(String q) {
        return q == null || q.isBlank() ? null
                : "%" + q.strip().replace("!", "!!").replace("%", "!%").replace("_", "!_").replace("[", "![") + "%";
    }

    private static void validId(long id) {
        if (id < 1) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
    }

    private static ClassificationNotFoundException notFound() {
        return new ClassificationNotFoundException("CATEGORY_NOT_FOUND", "Category not found");
    }
}
