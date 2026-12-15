package com.assistant.model.dto.document;

import com.assistant.common.enums.DocumentStatus;
import com.assistant.model.Document;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@AllArgsConstructor
public class DocumentResponse {

    private UUID id;
    private String fileName;
    private String contentType;
    private long sizeBytes;
    private DocumentStatus status;
    private String failureReason;
    private UUID uploadedBy;
    private Instant createdAt;
    private Instant updatedAt;

    public static DocumentResponse from(Document document) {
        return new DocumentResponse(
                document.getId(),
                document.getFileName(),
                document.getContentType(),
                document.getSizeBytes(),
                document.getStatus(),
                document.getFailureReason(),
                document.getUploadedBy(),
                document.getCreatedAt(),
                document.getUpdatedAt());
    }
}
