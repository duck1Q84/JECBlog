package jp.ac.jec.jecblog.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;
import java.util.Locale;
import jp.ac.jec.jecblog.validation.Utf8ByteLength;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotBlank @Size(min = 8, max = 72) @Utf8ByteLength(max = 72) String password,
        @NotBlank @Size(max = 100) String displayName) {

    public RegisterRequest {
        email = email == null ? null : email.strip().toLowerCase(Locale.ROOT);
        displayName = displayName == null ? null : displayName.strip();
    }

    @Override
    public String toString() {
        return "RegisterRequest[redacted]";
    }
}
