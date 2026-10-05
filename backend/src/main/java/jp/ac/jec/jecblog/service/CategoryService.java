package jp.ac.jec.jecblog.service;
import java.util.List;
import jp.ac.jec.jecblog.dto.CategoryResponse;
import jp.ac.jec.jecblog.repository.CategoryRepository;
import jp.ac.jec.jecblog.exception.ClassificationNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CategoryService {
    private final CategoryRepository repository;
    public List<CategoryResponse> list() {
        return repository.findAll(Sort.by("id")).stream().map(CategoryResponse::from).toList();
    }
    public CategoryResponse get(Long id) {
        return CategoryResponse.from(repository.findById(id).orElseThrow(() ->
            new ClassificationNotFoundException("CATEGORY_NOT_FOUND", "Category not found")));
    }
}
