package jp.ac.jec.jecblog.dto;
import jakarta.validation.constraints.NotNull;
import jp.ac.jec.jecblog.entity.Role;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.JsonNode;
public record AdminStatusRequest(@NotNull Boolean enabled) {
    @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
    public static AdminStatusRequest from(JsonNode node) {
        if (!node.isObject() || node.size()!=1 || !node.has("enabled") || !node.get("enabled").isBoolean())
            throw new IllegalArgumentException("Invalid management request");
        return new AdminStatusRequest(node.get("enabled").booleanValue());
    }
}
