package jp.ac.jec.jecblog.dto;
import java.util.List;
public record AdminTagPage(List<AdminTagResponse> content, long totalElements, int totalPages, int number, int size) {}
