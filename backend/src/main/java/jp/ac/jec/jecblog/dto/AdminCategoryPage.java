package jp.ac.jec.jecblog.dto;
import java.util.List;
public record AdminCategoryPage(List<AdminCategoryResponse> content, long totalElements, int totalPages, int number, int size) {}
