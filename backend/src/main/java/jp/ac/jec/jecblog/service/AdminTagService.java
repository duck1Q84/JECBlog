package jp.ac.jec.jecblog.service;

import jp.ac.jec.jecblog.dto.AdminTagPage;
import jp.ac.jec.jecblog.dto.AdminTagRequest;
import jp.ac.jec.jecblog.dto.AdminTagResponse;
import jp.ac.jec.jecblog.entity.Tag;
import jp.ac.jec.jecblog.exception.ClassificationConflictException;
import jp.ac.jec.jecblog.exception.ClassificationNotFoundException;
import jp.ac.jec.jecblog.repository.AdminTagRepository;
import jp.ac.jec.jecblog.repository.TagRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Admin tag management: list, create, edit and delete (delete detaches the tag from all articles). */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class AdminTagService {
    private final AdminTagRepository overview;
    private final TagRepository tags;
    private final TagService tagService;

    public AdminTagPage list(String q, int page, int size) {
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE || q != null && q.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        }
        var result = overview.search(likePattern(q),
                PageRequest.of(page, size, Sort.by(Sort.Order.asc("name"), Sort.Order.asc("id"))));
        return new AdminTagPage(result.getContent(), result.getTotalElements(), result.getTotalPages(), page, size);
    }

    public AdminTagResponse detail(long id) {
        validId(id);
        return overview.detail(id).orElseThrow(AdminTagService::notFound);
    }

    @Transactional
    public AdminTagResponse create(AdminTagRequest request) {
        ensureUnique(request, null);
        var tag = new Tag(request.name(), request.slug());
        flushOrConflict(() -> tags.saveAndFlush(tag));
        return detail(tag.getId());
    }

    @Transactional
    public AdminTagResponse update(long id, AdminTagRequest request) {
        validId(id);
        var tag = overview.lockById(id).orElseThrow(AdminTagService::notFound);
        ensureUnique(request, id);
        tag.rename(request.name(), request.slug());
        flushOrConflict(tags::flush);
        return detail(id);
    }

    /**
     * Same lock as article saves (TagRepository.lockAllByIds): an article being saved with this tag
     * either commits first and is detached here, or waits and then gets TAG_NOT_FOUND.
     */
    @Transactional
    public void delete(long id) {
        validId(id);
        overview.lockById(id).orElseThrow(AdminTagService::notFound);
        overview.detachFromArticles(id);
        overview.deleteTagById(id);
    }

    // Same normalized-name rule as user tag creation, so a user cannot later create a near-duplicate.
    private void ensureUnique(AdminTagRequest request, Long exceptId) {
        if (tagService.findSameName(request.name(), exceptId).isPresent()) {
            throw new ClassificationConflictException("TAG_NAME_EXISTS");
        }
        if (tags.findBySlug(request.slug()).filter(t -> !t.getId().equals(exceptId)).isPresent()) {
            throw new ClassificationConflictException("TAG_SLUG_EXISTS");
        }
    }

    /** A concurrent admin or user can still win the unique constraint between the check and the write. */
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
        return new ClassificationNotFoundException("TAG_NOT_FOUND", "Tag not found");
    }
}
