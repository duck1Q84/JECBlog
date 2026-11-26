package jp.ac.jec.jecblog.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jp.ac.jec.jecblog.service.TagNames;

public record TagRequest(@NotBlank @Size(max = 100) String name) {
    public TagRequest { name = name == null ? null : TagNames.display(name); }
}
