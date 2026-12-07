package jp.ac.jec.jecblog.service;

import java.time.LocalDateTime;

/** Published inside the request transaction; the mail is sent only after it commits. */
public record PasswordResetRequested(String email, String displayName, String token, LocalDateTime expiresAt) {
    @Override
    public String toString() {
        return "PasswordResetRequested[redacted]";
    }
}
