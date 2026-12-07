package jp.ac.jec.jecblog.service;

import java.io.IOException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HexFormat;
import jp.ac.jec.jecblog.dto.ImageUploadResponse;
import jp.ac.jec.jecblog.entity.UploadedImage;
import jp.ac.jec.jecblog.entity.User;
import jp.ac.jec.jecblog.exception.ImageException;
import jp.ac.jec.jecblog.repository.UploadedImageRepository;
import jp.ac.jec.jecblog.repository.UserRepository;
import jp.ac.jec.jecblog.validation.ImageUrls;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class ImageService {
    /** Uploads allowed per user in any 24-hour window; limits database growth from abuse. */
    public static final int DAILY_LIMIT = 30;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UploadedImageRepository images;
    private final UserRepository users;

    public record StoredImage(String contentType, byte[] data) {}

    @Transactional
    public ImageUploadResponse upload(Long userId, MultipartFile file) {
        if (file == null || file.isEmpty()) throw invalid();
        if (file.getSize() > UploadedImage.MAX_BYTES) throw tooLarge();
        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException exception) {
            throw invalid();
        }
        if (data.length == 0) throw invalid();
        if (data.length > UploadedImage.MAX_BYTES) throw tooLarge();
        // The client's Content-Type and file name are ignored; only the file signature decides.
        String contentType = detect(data);
        if (contentType == null) {
            throw new ImageException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "IMAGE_TYPE_UNSUPPORTED",
                    "Only JPEG, PNG, GIF and WebP images are accepted");
        }
        User owner = users.findById(userId).orElseThrow(() -> new BadCredentialsException("Authentication required"));
        LocalDateTime since = LocalDateTime.now(ZoneOffset.UTC).minusHours(24);
        if (images.countByOwnerIdAndCreatedAtAfter(owner.getId(), since) >= DAILY_LIMIT) {
            throw new ImageException(HttpStatus.TOO_MANY_REQUESTS, "IMAGE_QUOTA_EXCEEDED",
                    "Upload limit reached; try again later");
        }
        String token = HexFormat.of().formatHex(randomBytes());
        images.save(new UploadedImage(token, owner, contentType, data));
        return new ImageUploadResponse(ImageUrls.uploadedPath(token), contentType, data.length);
    }

    @Transactional(readOnly = true)
    public StoredImage find(String token) {
        if (token == null || !ImageUrls.TOKEN.matcher(token).matches()) throw notFound();
        return images.findByToken(token)
                .map(image -> new StoredImage(image.getContentType(), image.getData()))
                .orElseThrow(ImageService::notFound);
    }

    static String detect(byte[] d) {
        if (d.length >= 3 && (d[0] & 0xff) == 0xff && (d[1] & 0xff) == 0xd8 && (d[2] & 0xff) == 0xff) return "image/jpeg";
        if (startsWith(d, 0, new byte[] {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n'})) return "image/png";
        if (startsWith(d, 0, "GIF87a".getBytes()) || startsWith(d, 0, "GIF89a".getBytes())) return "image/gif";
        if (startsWith(d, 0, "RIFF".getBytes()) && startsWith(d, 8, "WEBP".getBytes())) return "image/webp";
        return null;
    }

    private static boolean startsWith(byte[] data, int offset, byte[] prefix) {
        if (data.length < offset + prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) if (data[offset + i] != prefix[i]) return false;
        return true;
    }

    private static byte[] randomBytes() {
        byte[] bytes = new byte[16];
        RANDOM.nextBytes(bytes);
        return bytes;
    }

    private static ImageException invalid() {
        return new ImageException(HttpStatus.BAD_REQUEST, "IMAGE_REQUIRED", "Select an image file");
    }

    public static ImageException tooLarge() {
        return new ImageException(HttpStatus.PAYLOAD_TOO_LARGE, "IMAGE_TOO_LARGE", "Images must be 2MB or smaller");
    }

    private static ImageException notFound() {
        return new ImageException(HttpStatus.NOT_FOUND, "IMAGE_NOT_FOUND", "Image not found");
    }
}
