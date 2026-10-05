package jp.ac.jec.jecblog.controller;
import java.util.List;
import jp.ac.jec.jecblog.dto.CategoryResponse;
import jp.ac.jec.jecblog.service.CategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
@RestController
@RequestMapping("/api/categories")
@RequiredArgsConstructor
public class CategoryController {
    private final CategoryService service;
    @GetMapping
    public List<CategoryResponse> list() { return service.list(); }
    @GetMapping("/{id}")
    public CategoryResponse get(@PathVariable Long id) { return service.get(id); }
}
