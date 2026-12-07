package jp.ac.jec.jecblog.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;
import jp.ac.jec.jecblog.entity.PasswordResetToken;
import jp.ac.jec.jecblog.entity.User;
import jp.ac.jec.jecblog.exception.PasswordResetException;
import jp.ac.jec.jecblog.repository.PasswordResetTokenRepository;
import jp.ac.jec.jecblog.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PasswordResetService {
    public static final Duration VALIDITY = Duration.ofMinutes(30);
    /** Emails per account per hour; further requests are silently ignored. */
    public static final int HOURLY_LIMIT = 3;
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final UserRepository users;
    private final PasswordResetTokenRepository tokens;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher events;

    /**
     * Always completes normally so the response never reveals whether the email is registered.
     * Unknown, disabled and rate-limited accounts receive nothing.
     */
    @Transactional
    public void request(String email) {
        LocalDateTime now = now();
        tokens.deleteCreatedBefore(now.minusDays(1));
        var found = users.findByEmail(email);
        if (found.isEmpty() || !found.get().isEnabled()) return;
        // Lock order: user row, then its token rows (same as confirm).
        User user = users.lockById(found.get().getId()).orElse(null);
        if (user == null || !user.isEnabled()) return;
        if (tokens.countByUserIdAndCreatedAtAfter(user.getId(), now.minusHours(1)) >= HOURLY_LIMIT) {
            log.info("Password reset email suppressed by hourly limit for user {}", user.getId());
            return;
        }
        tokens.invalidateUnused(user.getId(), now);
        String raw = Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes());
        LocalDateTime expiresAt = now.plus(VALIDITY);
        tokens.save(new PasswordResetToken(user, hash(raw), now, expiresAt));
        events.publishEvent(new PasswordResetRequested(user.getEmail(), user.getDisplayName(), raw, expiresAt));
    }

    @Transactional(readOnly = true)
    public void verify(String raw) {
        var token = find(raw);
        if (!token.isUsable(now()) || !token.getUser().isEnabled()) throw new PasswordResetException();
    }

    @Transactional
    public void confirm(String raw, String newPassword) {
        if (raw == null || !TOKEN.matcher(raw).matches()) throw new PasswordResetException();
        Long userId = tokens.findUserIdByTokenHash(hash(raw)).orElseThrow(PasswordResetException::new);
        User user = users.lockById(userId).orElseThrow(PasswordResetException::new);
        // Re-read under lock so two submissions of the same link cannot both succeed.
        PasswordResetToken token = tokens.lockByTokenHash(hash(raw)).orElseThrow(PasswordResetException::new);
        LocalDateTime now = now();
        if (!token.isUsable(now) || !user.isEnabled()) throw new PasswordResetException();
        user.changePassword(passwordEncoder.encode(newPassword));
        token.markUsed(now);
        users.saveAndFlush(user);
        tokens.invalidateUnused(userId, now);
    }

    private PasswordResetToken find(String raw) {
        if (raw == null || !TOKEN.matcher(raw).matches()) throw new PasswordResetException();
        return tokens.findByTokenHash(hash(raw)).orElseThrow(PasswordResetException::new);
    }

    static String hash(String raw) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.US_ASCII));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private static byte[] randomBytes() {
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        return bytes;
    }
}
