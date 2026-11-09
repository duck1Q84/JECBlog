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
