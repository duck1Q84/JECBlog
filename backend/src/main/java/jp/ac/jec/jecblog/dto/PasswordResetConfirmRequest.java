package jp.ac.jec.jecblog.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import jp.ac.jec.jecblog.validation.Utf8ByteLength;

/** The password rules match registration. */
public record PasswordResetConfirmRequest(
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank @Size(max = 100) String token,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotBlank @Size(min = 8, max = 72) @Utf8ByteLength(max = 72) String password) {
    @Override
    public String toString() {
        return "PasswordResetConfirmRequest[redacted]";
    }
}
