package jp.ac.jec.jecblog.service;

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

/** Admin category management: list, create and edit. Categories cannot be deleted. */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminCategoryService {
    private final AdminCategoryRepository overview;
    private final CategoryRepository categories;

    public AdminCategoryPage list(String q, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE || q != null && q.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        var result = overview.search(likePattern(q),
                PageRequest.of(page, size, Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"))));
        return new AdminCategoryPage(result.getContent(), result.getTotalElements(), result.getTotalPages(), page, size);
    }

    public AdminCategoryResponse detail(long id) {
        validId(id);
        return overview.detail(id).orElseThrow(AdminCategoryService::notFound);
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
        ensureUnique(request, id);
        category.update(request.name(), request.slug(), request.description());
        flushOrConflict(categories::flush);
        return detail(id);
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
