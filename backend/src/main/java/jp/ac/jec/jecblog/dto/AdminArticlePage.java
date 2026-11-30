package jp.ac.jec.jecblog.dto;
import java.util.List;
public record AdminArticlePage(List<AdminArticleResponse> content,long totalElements,int totalPages,int number,int size) {}
