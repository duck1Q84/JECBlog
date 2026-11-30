package jp.ac.jec.jecblog.dto;
import jakarta.validation.constraints.NotNull;
public record AdminCommentVisibilityRequest(@NotNull Boolean hidden) {}
