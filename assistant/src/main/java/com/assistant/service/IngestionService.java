package com.assistant.service;

import com.assistant.common.enums.DocumentStatus;
import com.assistant.helper.DocumentChunker;
import com.assistant.model.Document;
import com.assistant.model.dto.document.TextChunk;
import com.assistant.repository.ChunkRepository;
import com.assistant.repository.DocumentRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Turns a stored file into searchable chunks: download, extract text, split, embed, save.
 * Safe to run twice for the same document: chunks are replaced, never duplicated.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IngestionService {

    private static final int EMBEDDING_BATCH_SIZE = 32;
    private static final int MAX_REASON_LENGTH = 1000;

    private final DocumentRepository documentRepository;
    private final ChunkRepository chunkRepository;
    private final StorageService storageService;
    private final DocumentChunker documentChunker;
    private final EmbeddingModel embeddingModel;
    private final TransactionTemplate transactionTemplate;
    private final AnswerCache answerCache;

    /** Throws on failures worth retrying (storage, embedding model, database); the caller decides on retries. */
    public void ingest(UUID documentId) {
        Document document = documentRepository.findById(documentId).orElse(null);
        if (document == null) {
            log.info("Document {} was deleted before ingestion; skipping", documentId);
            return;
        }
        if (document.getStatus() == DocumentStatus.READY) {
            log.info("Document {} is already ingested; skipping duplicate message", documentId);
            return;
        }
        document.setStatus(DocumentStatus.PROCESSING);
        document.setFailureReason(null);
        documentRepository.save(document);

        List<TextChunk> chunks = documentChunker.chunk(download(document.getStorageKey()), document.getContentType());
        if (chunks.isEmpty()) {
            markFailed(documentId, "No text found in the file. Scanned PDFs (images of text) are not supported.");
            return;
        }
        // Embedding is slow, so it happens before the transaction opens
        List<float[]> embeddings = embed(chunks);

        Boolean saved = transactionTemplate.execute(tx -> {
            // Locks the row, so two workers handling the same document can't interleave their chunk writes
            Document locked = documentRepository.findWithLockById(documentId).orElse(null);
            if (locked == null) {
                log.info("Document {} was deleted during ingestion; discarding its chunks", documentId);
                return false;
            }
            chunkRepository.deleteByDocumentId(documentId);
            chunkRepository.insert(documentId, locked.getWorkspaceId(), chunks, embeddings);
            locked.setStatus(DocumentStatus.READY);
            locked.setFailureReason(null);
            return true;
        });
        if (Boolean.TRUE.equals(saved)) {
            answerCache.evictWorkspace(document.getWorkspaceId()); // answers cached before this document are stale
            log.info("Ingested document {} into {} chunks", documentId, chunks.size());
        }
    }

    public void markFailed(UUID documentId, String reason) {
        documentRepository.findById(documentId).ifPresent(document -> {
            document.setStatus(DocumentStatus.FAILED);
            document.setFailureReason(reason.length() > MAX_REASON_LENGTH ? reason.substring(0, MAX_REASON_LENGTH) : reason);
            documentRepository.save(document);
            log.warn("Document {} failed ingestion: {}", documentId, reason);
        });
    }

    private byte[] download(String storageKey) {
        try (InputStream in = storageService.get(storageKey)) {
            return in.readAllBytes();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private List<float[]> embed(List<TextChunk> chunks) {
        List<float[]> embeddings = new ArrayList<>(chunks.size());
        for (int from = 0; from < chunks.size(); from += EMBEDDING_BATCH_SIZE) {
            List<String> batch = chunks.subList(from, Math.min(from + EMBEDDING_BATCH_SIZE, chunks.size()))
                    .stream().map(TextChunk::content).toList();
            embeddings.addAll(embeddingModel.embed(batch));
        }
        return embeddings;
    }
}
