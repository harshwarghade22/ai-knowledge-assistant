package com.assistant.repository;

import com.assistant.model.dto.document.TextChunk;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

/**
 * Plain JDBC for document_chunks: the pgvector and tsvector columns have no JPA mapping,
 * and batch inserts are simpler here. Callers run these inside a transaction.
 */
@Repository
@RequiredArgsConstructor
public class ChunkRepository {

    private final JdbcTemplate jdbcTemplate;

    public void deleteByDocumentId(UUID documentId) {
        jdbcTemplate.update("DELETE FROM document_chunks WHERE document_id = ?", documentId);
    }

    /** {@code embeddings.get(i)} belongs to {@code chunks.get(i)}. */
    public void insert(UUID documentId, UUID workspaceId, List<TextChunk> chunks, List<float[]> embeddings) {
        jdbcTemplate.batchUpdate("""
                        INSERT INTO document_chunks (document_id, workspace_id, chunk_index, page_number, content, embedding)
                        VALUES (?, ?, ?, ?, ?, ?::vector)""",
                IntStream.range(0, chunks.size())
                        .mapToObj(i -> new Object[]{documentId, workspaceId, chunks.get(i).index(),
                                chunks.get(i).pageNumber(), chunks.get(i).content(), toVector(embeddings.get(i))})
                        .toList());
    }

    public int countByDocumentId(UUID documentId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM document_chunks WHERE document_id = ?", Integer.class, documentId);
        return count == null ? 0 : count;
    }

    /** pgvector's text form: [0.1,0.2,...] */
    private static String toVector(float[] values) {
        StringBuilder sb = new StringBuilder(values.length * 10).append('[');
        for (int i = 0; i < values.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(values[i]);
        }
        return sb.append(']').toString();
    }
}
