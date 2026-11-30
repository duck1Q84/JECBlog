package jp.ac.jec.jecblog.dto;
import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.validation.constraints.NotNull;
import jp.ac.jec.jecblog.entity.ArticleStatus;
public record AdminArticleStatusRequest(@NotNull ArticleStatus status) {
 @JsonCreator(mode=JsonCreator.Mode.DELEGATING)
 public static AdminArticleStatusRequest from(JsonNode node) {
  if(!node.isObject()||node.size()!=1||!node.has("status")||!node.get("status").isTextual())throw new IllegalArgumentException("Invalid status request");
  return new AdminArticleStatusRequest(ArticleStatus.valueOf(node.get("status").textValue()));
 }
}
