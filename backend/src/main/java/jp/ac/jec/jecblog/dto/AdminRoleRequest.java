package jp.ac.jec.jecblog.dto;
import jakarta.validation.constraints.NotNull;
import jp.ac.jec.jecblog.entity.Role;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.JsonNode;
public record AdminRoleRequest(@NotNull Role role) {
    @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
    public static AdminRoleRequest from(JsonNode node) {
        if (!node.isObject() || node.size()!=1 || !node.has("role") || !node.get("role").isTextual())
            throw new IllegalArgumentException("Invalid management request");
        return new AdminRoleRequest(Role.valueOf(node.get("role").textValue()));
    }
}
