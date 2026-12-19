package com.assistant.service;

import com.assistant.common.enums.DocumentStatus;
import com.assistant.common.enums.FileType;
import com.assistant.common.utils.HashUtils;
import com.assistant.config.DocumentProperties;
import com.assistant.exception.ApiException;
import com.assistant.exception.ErrorCode;
import com.assistant.helper.FileTypeDetector;
import com.assistant.model.Document;
import com.assistant.model.dto.PageResponse;
import com.assistant.model.dto.document.DocumentResponse;
import com.assistant.model.dto.document.UploadResult;
import com.assistant.repository.DocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {

    private static final int MAX_FILE_NAME_LENGTH = 255;

    private final DocumentRepository documentRepository;
    private final WorkspaceService workspaceService;
    private final StorageService storageService;
    private final IngestionPublisher ingestionPublisher;
    private final FileTypeDetector fileTypeDetector;
    private final DocumentProperties properties;
    private final AnswerCache answerCache;

    /**
     * Validates the file, skips it if the workspace already has identical bytes, otherwise stores it,
     * saves it as QUEUED and queues it for ingestion. The file is streamed, never held in memory whole.
     */
    public UploadResult upload(UUID userId, UUID workspaceId, MultipartFile file) {
        workspaceService.requireMember(userId, workspaceId);

        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.EMPTY_FILE);
        }
        if (file.getSize() > properties.getMaxFileSize().toBytes()) {
            throw new ApiException(ErrorCode.FILE_TOO_LARGE,
                    "Files can be at most " + properties.getMaxFileSize().toMegabytes() + " MB");
        }

        String fileName = cleanFileName(file.getOriginalFilename());
        FileType fileType = fileTypeDetector.detect(readSample(file), fileName)
                .orElseThrow(() -> new ApiException(ErrorCode.UNSUPPORTED_FILE_TYPE));
        String hash = hash(file);

        var existing = documentRepository.findByWorkspaceIdAndContentHash(workspaceId, hash);
        if (existing.isPresent()) {
            return new UploadResult(DocumentResponse.from(existing.get()), true);
        }

        UUID documentId = UUID.randomUUID();
        String storageKey = "workspaces/%s/documents/%s/%s".formatted(workspaceId, documentId, safeKeyPart(fileName));
        try (InputStream content = file.getInputStream()) {
            storageService.put(storageKey, content, file.getSize(), fileType.getContentType());
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }

        Document document = new Document();
        document.setId(documentId);
        document.setWorkspaceId(workspaceId);
        document.setFileName(fileName);
        document.setContentType(fileType.getContentType());
        document.setStorageKey(storageKey);
        document.setSizeBytes(file.getSize());
        document.setContentHash(hash);
        document.setStatus(DocumentStatus.QUEUED);
        document.setUploadedBy(userId);
        try {
            document = documentRepository.saveAndFlush(document);
        } catch (DataIntegrityViolationException ex) {
            // The same file was uploaded twice at the same moment: keep the first, drop our copy
            storageService.delete(storageKey);
            Document winner = documentRepository.findByWorkspaceIdAndContentHash(workspaceId, hash).orElseThrow(() -> ex);
            return new UploadResult(DocumentResponse.from(winner), true);
        }

        ingestionPublisher.publish(documentId, workspaceId);
        return new UploadResult(DocumentResponse.from(document), false);
    }

    public PageResponse<DocumentResponse> list(UUID userId, UUID workspaceId, int page, int size) {
        workspaceService.requireMember(userId, workspaceId);
        int pageSize = Math.clamp(size, 1, properties.getMaxPageSize());
        var request = PageRequest.of(Math.max(page, 0), pageSize, Sort.by(Sort.Direction.DESC, "createdAt"));
        return PageResponse.from(documentRepository.findByWorkspaceId(workspaceId, request), DocumentResponse::from);
    }

    public DocumentResponse get(UUID userId, UUID workspaceId, UUID documentId) {
        workspaceService.requireMember(userId, workspaceId);
        return DocumentResponse.from(find(workspaceId, documentId));
    }

    /** Admins only. Removes the stored file and the row (its chunks go with it via ON DELETE CASCADE) and clears the workspace's cached answers. */
    public void delete(UUID userId, UUID workspaceId, UUID documentId) {
        workspaceService.requireAdmin(userId, workspaceId);
        Document document = find(workspaceId, documentId);
        storageService.delete(document.getStorageKey());
        documentRepository.delete(document);
        answerCache.evictWorkspace(workspaceId);
    }

    private Document find(UUID workspaceId, UUID documentId) {
        return documentRepository.findByIdAndWorkspaceId(documentId, workspaceId)
                .orElseThrow(() -> new ApiException(ErrorCode.DOCUMENT_NOT_FOUND));
    }

    private static byte[] readSample(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return in.readNBytes(FileTypeDetector.SAMPLE_SIZE);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static String hash(MultipartFile file) {
        try (InputStream in = file.getInputStream()) {
            return HashUtils.sha256Hex(in);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** The name shown to users: no directory parts, trimmed, bounded. */
    private static String cleanFileName(String original) {
        String name = StringUtils.getFilename(StringUtils.hasText(original) ? original.replace('\\', '/') : "");
        name = name == null ? "" : name.strip();
        if (name.isEmpty()) {
            name = "document";
        }
        return name.length() > MAX_FILE_NAME_LENGTH ? name.substring(name.length() - MAX_FILE_NAME_LENGTH) : name;
    }

    /** The name inside the storage key: only characters that are safe in any S3 client or URL. */
    private static String safeKeyPart(String fileName) {
        String safe = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        return safe.isBlank() ? "document" : safe;
    }
}
