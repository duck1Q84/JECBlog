package jp.ac.jec.jecblog.controller;

import java.net.URI;
import java.time.Duration;
import jp.ac.jec.jecblog.dto.ImageUploadResponse;
import jp.ac.jec.jecblog.service.ImageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/images")
@RequiredArgsConstructor
public class ImageController {
    private final ImageService images;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ImageUploadResponse> upload(@AuthenticationPrincipal Jwt jwt,
                                                      @RequestParam(name = "file", required = false) MultipartFile file) {
        ImageUploadResponse body = images.upload(Long.valueOf(jwt.getSubject()), file);
        return ResponseEntity.created(URI.create(body.url())).body(body);
    }

    @GetMapping("/{token}")
    public ResponseEntity<byte[]> image(@PathVariable String token) {
        ImageService.StoredImage image = images.find(token);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.contentType()))
                // Content never changes for a token, so browsers may cache it for a long time.
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline")
                .header("Content-Security-Policy", "default-src 'none'; sandbox")
                .body(image.data());
    }
}
