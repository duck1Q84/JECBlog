package jp.ac.jec.jecblog.service;
import java.util.List;
import jp.ac.jec.jecblog.dto.TagResponse;
import jp.ac.jec.jecblog.repository.TagRepository;
import jp.ac.jec.jecblog.exception.ClassificationNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TagService {
    private final TagRepository repository;
    private final org.springframework.transaction.PlatformTransactionManager transactionManager;

    // Bounded batches also normalize legacy names without changing existing rows or the schema.
    public List<TagResponse> search(String query) {
        String key = TagNames.key(query);
        if (key.length() > 100) throw new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid tag query");
        var matches = new java.util.ArrayList<TagResponse>();
        long after = 0;
        while (true) {
            var batch = repository.findByIdGreaterThanOrderByIdAsc(after, org.springframework.data.domain.PageRequest.of(0, 200));
            for (var tag : batch) {
                if (TagNames.key(tag.getName()).contains(key)) matches.add(TagResponse.from(tag));
                if (matches.size() == 20) return matches;
            }
            if (batch.size() < 200) return matches;
            after = batch.get(batch.size() - 1).getId();
        }
    }

    private java.util.Optional<jp.ac.jec.jecblog.entity.Tag> existing(String name) {
        return findSameName(name, null);
    }

    /** A tag whose normalized name equals {@code name}, ignoring the tag with id {@code exceptId}. */
    public java.util.Optional<jp.ac.jec.jecblog.entity.Tag> findSameName(String name, Long exceptId) {
        var databaseMatch = repository.findByName(name).filter(t -> !t.getId().equals(exceptId));
        if (databaseMatch.isPresent()) return databaseMatch;
        long after = 0;
        while (true) {
            var batch = repository.findByIdGreaterThanOrderByIdAsc(after, org.springframework.data.domain.PageRequest.of(0, 200));
            var match = batch.stream().filter(t -> !t.getId().equals(exceptId)
                    && TagNames.key(t.getName()).equals(TagNames.key(name))).findFirst();
            if (match.isPresent() || batch.size() < 200) return match;
            after = batch.get(batch.size() - 1).getId();
        }
    }

    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public TagResponse create(jp.ac.jec.jecblog.dto.TagRequest request) {
        String name = request.name();
        var match = existing(name);
        if (match.isPresent()) return TagResponse.from(match.get());
        var transaction = new org.springframework.transaction.support.TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(org.springframework.transaction.TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            return transaction.execute(status -> TagResponse.from(repository.saveAndFlush(
                    new jp.ac.jec.jecblog.entity.Tag(name, TagNames.slug(name)))));
        } catch (org.springframework.dao.DataIntegrityViolationException exception) {
            // Read only after the failed insert transaction has rolled back.
            return existing(name).map(TagResponse::from).orElseThrow(() ->
                    new org.springframework.web.server.ResponseStatusException(
                            org.springframework.http.HttpStatus.CONFLICT, "Tag creation conflict"));
        }
    }
    public List<TagResponse> list(String sort) {
        if ("usage".equals(sort)) {
            return repository.findByPublishedUsage(jp.ac.jec.jecblog.entity.ArticleStatus.PUBLISHED)
                    .stream().map(TagResponse::from).toList();
        }
        if (!"id".equals(sort)) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST, "Invalid tag sort");
        }
        return list();
    }
    public List<TagResponse> list() {
        return repository.findAll(Sort.by("id")).stream().map(TagResponse::from).toList();
    }
    public TagResponse get(Long id) {
        return TagResponse.from(repository.findById(id).orElseThrow(() ->
            new ClassificationNotFoundException("TAG_NOT_FOUND", "Tag not found")));
    }
}
