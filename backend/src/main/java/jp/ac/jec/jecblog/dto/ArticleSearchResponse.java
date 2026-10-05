package jp.ac.jec.jecblog.dto;

import java.util.List;

public record ArticleSearchResponse(List<ArticleResponse> content, int page, int size,
                                    long totalElements, int totalPages) {}