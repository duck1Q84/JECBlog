package jp.ac.jec.jecblog;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import jp.ac.jec.jecblog.service.ImageService;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ImageIntegrationTests {
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 13, 'I', 'H', 'D', 'R'};
    static final byte[] JPEG = {(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0, 0, 16, 'J', 'F', 'I', 'F'};
    static final byte[] GIF = "GIF89a\u0001\u0000\u0001\u0000".getBytes();
    static final byte[] WEBP = {'R', 'I', 'F', 'F', 26, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P', '8', ' '};

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper mapper;
    @Autowired UserRepository users;
    @Autowired ArticleRepository articles;
    @Autowired UploadedImageRepository images;
    @Autowired PasswordEncoder encoder;
    User alice;
    String token;

    @BeforeEach void prepare() throws Exception {
        clean();
        alice = users.saveAndFlush(new User("image@example.com", encoder.encode("TestPass123!"), "Alice"));
        token = login(alice.getEmail());
    }

    @AfterEach void clean() { images.deleteAll(); articles.deleteAll(); users.deleteAll(); }

    String login(String email) throws Exception {
        return mapper.readTree(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("email", email, "password", "TestPass123!"))))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }

    MockMultipartFile file(byte[] data, String declaredType) {
        return new MockMultipartFile("file", "upload.bin", declaredType, data);
    }

    String upload(byte[] data) throws Exception {
        return mapper.readTree(mvc.perform(multipart("/api/images").file(file(data, "image/png"))
                .header("Authorization", "Bearer " + token)).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("url").asText();
    }

    @Test void uploadsEachSupportedTypeAndServesItPubliclyWithSafeHeaders() throws Exception {
        var expected = new LinkedHashMap<byte[], String>();
        expected.put(PNG, "image/png"); expected.put(JPEG, "image/jpeg");
        expected.put(GIF, "image/gif"); expected.put(WEBP, "image/webp");
        for (var entry : expected.entrySet()) {
            // The declared type is deliberately wrong: the server decides by file signature.
            var response = mvc.perform(multipart("/api/images").file(file(entry.getKey(), "text/html"))
                    .header("Authorization", "Bearer " + token))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.url", matchesPattern("/api/images/[0-9a-f]{32}")))
                    .andExpect(jsonPath("$.contentType").value(entry.getValue()))
                    .andExpect(jsonPath("$.size").value(entry.getKey().length))
                    .andReturn().getResponse();
            String url = mapper.readTree(response.getContentAsString()).get("url").asText();
            assertThat(response.getHeader("Location")).endsWith(url);
            mvc.perform(get(url)).andExpect(status().isOk())
                    .andExpect(content().contentType(entry.getValue()))
                    .andExpect(content().bytes(entry.getKey()))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(header().string("Content-Security-Policy", "default-src 'none'; sandbox"))
                    .andExpect(header().string("Cache-Control", containsString("max-age=31536000")));
        }
        assertThat(images.findAll()).hasSize(4).allSatisfy(image -> {
            assertThat(image.getOwner().getId()).isEqualTo(alice.getId());
            assertThat(image.getSizeBytes()).isEqualTo(image.getData().length);
        });
    }

    @Test void uploadRequiresAuthentication() throws Exception {
        mvc.perform(multipart("/api/images").file(file(PNG, "image/png"))).andExpect(status().isUnauthorized());
        mvc.perform(multipart("/api/images").file(file(PNG, "image/png")).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized());
        assertThat(images.count()).isZero();
    }

    @Test void rejectsNonImagesEmptyMissingAndOversizedFilesWithoutStoring() throws Exception {
        for (byte[] data : List.of("<svg xmlns='http://www.w3.org/2000/svg'/>".getBytes(),
                "<html><script>alert(1)</script>".getBytes(), "GIF8".getBytes(), new byte[] {'R', 'I', 'F', 'F'})) {
            mvc.perform(multipart("/api/images").file(file(data, "image/png")).header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnsupportedMediaType()).andExpect(jsonPath("$.code").value("IMAGE_TYPE_UNSUPPORTED"));
        }
        mvc.perform(multipart("/api/images").file(file(new byte[0], "image/png")).header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("IMAGE_REQUIRED"));
        mvc.perform(multipart("/api/images").file(new MockMultipartFile("other", "a.png", "image/png", PNG))
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("IMAGE_REQUIRED"));
        byte[] large = Arrays.copyOf(PNG, UploadedImage.MAX_BYTES + 1);
        mvc.perform(multipart("/api/images").file(file(large, "image/png")).header("Authorization", "Bearer " + token))
                .andExpect(status().isPayloadTooLarge()).andExpect(jsonPath("$.code").value("IMAGE_TOO_LARGE"));
        byte[] maximum = Arrays.copyOf(PNG, UploadedImage.MAX_BYTES);
        upload(maximum);
        assertThat(images.count()).isEqualTo(1);
    }

    @Test void unknownOrMalformedTokensReturnNotFound() throws Exception {
        upload(PNG);
        for (String path : List.of("/api/images/" + "0".repeat(32), "/api/images/abc", "/api/images/" + "G".repeat(32),
                "/api/images/1")) {
            mvc.perform(get(path)).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("IMAGE_NOT_FOUND"));
        }
    }

    @Test void limitsUploadsPerUserPerDay() throws Exception {
        for (int i = 0; i < ImageService.DAILY_LIMIT; i++) upload(PNG);
        mvc.perform(multipart("/api/images").file(file(PNG, "image/png")).header("Authorization", "Bearer " + token))
                .andExpect(status().isTooManyRequests()).andExpect(jsonPath("$.code").value("IMAGE_QUOTA_EXCEEDED"));
        // The limit is per user.
        users.saveAndFlush(new User("image-bob@example.com", encoder.encode("TestPass123!"), "Bob"));
        token = login("image-bob@example.com");
        upload(PNG);
        assertThat(images.count()).isEqualTo(ImageService.DAILY_LIMIT + 1);
    }

    @Test void uploadedPathIsAcceptedAsAvatarAndCoverButOtherRelativePathsAreNot() throws Exception {
        String url = upload(PNG);
        mvc.perform(put("/api/users/me").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(Map.of("displayName", "Alice", "avatarUrl", url))))
                .andExpect(status().isOk()).andExpect(jsonPath("$.avatarUrl").value(url));
        var article = new LinkedHashMap<String, Object>();
        article.put("title", "Cover"); article.put("content", "body"); article.put("status", "DRAFT");
        article.put("coverImageUrl", url);
        mvc.perform(post("/api/articles").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                .content(mapper.writeValueAsString(article)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.coverImageUrl").value(url));
        for (String bad : List.of("/api/images/abc", "/api/images/" + "a".repeat(32) + "/x", "/api/images/../users/me",
                "/etc/passwd", "/api/images/" + "A".repeat(32), "//example.com/a.png", "javascript:alert(1)")) {
            mvc.perform(put("/api/users/me").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(Map.of("displayName", "Alice", "avatarUrl", bad))))
                    .andExpect(status().isBadRequest());
            article.put("coverImageUrl", bad);
            mvc.perform(post("/api/articles").header("Authorization", "Bearer " + token).contentType(MediaType.APPLICATION_JSON)
                    .content(mapper.writeValueAsString(article))).andExpect(status().isBadRequest());
        }
        assertThat(users.findById(alice.getId()).orElseThrow().getAvatarUrl()).isEqualTo(url);
    }
}
