package jp.ac.jec.jecblog.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.*;

public record PasswordResetTokenRequest(
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY) @NotBlank @Size(max = 100) String token) {
    @Override
    public String toString() {
        return "PasswordResetTokenRequest[redacted]";
    }
}
