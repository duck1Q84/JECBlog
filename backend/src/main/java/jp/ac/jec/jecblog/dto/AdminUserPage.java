package jp.ac.jec.jecblog.dto;
import java.util.List;
public record AdminUserPage(List<AdminUserResponse> content, long totalElements, int totalPages, int number, int size) {}
