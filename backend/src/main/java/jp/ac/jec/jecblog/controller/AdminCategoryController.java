package jp.ac.jec.jecblog.controller;

import jakarta.validation.Valid;
import jp.ac.jec.jecblog.dto.AdminCategoryPage;
import jp.ac.jec.jecblog.dto.AdminCategoryRequest;
import jp.ac.jec.jecblog.dto.AdminCategoryResponse;
import jp.ac.jec.jecblog.service.AdminCategoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

// ADMIN role is enforced for /api/admin/** in SecurityConfig.
@RestController
@RequestMapping("/api/admin/categories")
@RequiredArgsConstructor
public class AdminCategoryController {
    private final AdminCategoryService service;

    @GetMapping
    public AdminCategoryPage list(@RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return service.list(q, page, size);
    }

    @GetMapping("/{id}")
    public AdminCategoryResponse detail(@PathVariable long id) { return service.detail(id); }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AdminCategoryResponse create(@Valid @RequestBody AdminCategoryRequest request) { return service.create(request); }

    @PutMapping("/{id}")
    public AdminCategoryResponse update(@PathVariable long id, @Valid @RequestBody AdminCategoryRequest request) {
        return service.update(id, request);
    }

    /** Moves the category's articles to 「その他」 and deletes the category. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable long id) { service.delete(id); }
}
