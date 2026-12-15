package com.assistant.common.enums;

import lombok.Getter;

/** File types the assistant accepts. */
@Getter
public enum FileType {

    PDF("application/pdf"),
    MARKDOWN("text/markdown");

    private final String contentType;

    FileType(String contentType) {
        this.contentType = contentType;
    }
}
