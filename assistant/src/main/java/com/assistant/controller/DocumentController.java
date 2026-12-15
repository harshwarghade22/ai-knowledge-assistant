package com.assistant.controller;

import com.assistant.model.dto.PageResponse;
import com.assistant.model.dto.document.DocumentResponse;
import com.assistant.model.dto.document.UploadResult;
import com.assistant.security.CurrentUserId;
import com.assistant.service.DocumentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

@RestController
@RequestMapping("/api/workspaces/{workspaceId}/documents")
@RequiredArgsConstructor
@Tag(name = "Documents")
public class DocumentController {

    private final DocumentService documentService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Upload a PDF or Markdown file",
            description = "202 with status QUEUED for a new file; 200 with the existing document "
                    + "if the workspace already has identical content.")
    public ResponseEntity<DocumentResponse> upload(@CurrentUserId UUID userId,
                                                   @PathVariable UUID workspaceId,
                                                   @RequestPart("file") MultipartFile file) {
        UploadResult result = documentService.upload(userId, workspaceId, file);
        HttpStatus status = result.isDuplicate() ? HttpStatus.OK : HttpStatus.ACCEPTED;
        return ResponseEntity.status(status).body(result.getDocument());
    }

    @GetMapping
    @Operation(summary = "List documents with their status, newest first")
    public PageResponse<DocumentResponse> list(@CurrentUserId UUID userId,
                                               @PathVariable UUID workspaceId,
                                               @RequestParam(defaultValue = "0") int page,
                                               @RequestParam(defaultValue = "20") int size) {
        return documentService.list(userId, workspaceId, page, size);
    }

    @GetMapping("/{documentId}")
    @Operation(summary = "One document's status and failure reason")
    public DocumentResponse get(@CurrentUserId UUID userId,
                                @PathVariable UUID workspaceId,
                                @PathVariable UUID documentId) {
        return documentService.get(userId, workspaceId, documentId);
    }

    @DeleteMapping("/{documentId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Delete a document and its stored file (admins only)")
    public void delete(@CurrentUserId UUID userId,
                       @PathVariable UUID workspaceId,
                       @PathVariable UUID documentId) {
        documentService.delete(userId, workspaceId, documentId);
    }
}
