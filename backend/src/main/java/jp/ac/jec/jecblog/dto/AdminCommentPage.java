package jp.ac.jec.jecblog.dto;
import java.util.List;
public record AdminCommentPage(List<AdminCommentResponse> content,long totalElements,int totalPages,int number,int size) {}
