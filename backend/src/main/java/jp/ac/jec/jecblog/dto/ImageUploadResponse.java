package jp.ac.jec.jecblog.dto;

/** url is a site-relative path such as /api/images/{token}; it can be stored as avatarUrl or coverImageUrl. */
public record ImageUploadResponse(String url, String contentType, int size) {}
