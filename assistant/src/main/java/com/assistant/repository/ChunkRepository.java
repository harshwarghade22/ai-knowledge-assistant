package com.assistant.repository;

import com.assistant.model.dto.question.SearchHit;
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

    /**
     * Hybrid search inside one workspace: the {@code candidates} nearest chunks by meaning and the
     * {@code candidates} best keyword matches, merged with Reciprocal Rank Fusion (k = 60), best first.
     */
    // shortcut: HNSW filters by workspace after the index scan, so a small workspace in a huge table can get fewer than `candidates` vector hits; enable pgvector iterative scans then
    public List<SearchHit> search(UUID workspaceId, String question, float[] questionEmbedding, int candidates) {
        return jdbcTemplate.query("""
                        WITH semantic AS (
                            SELECT id, distance, row_number() OVER (ORDER BY distance) AS rank
                            FROM (SELECT id, embedding <=> ?::vector AS distance
                                  FROM document_chunks WHERE workspace_id = ?
                                  ORDER BY distance LIMIT ?) nearest
                        ),
                        keyword AS (
                            SELECT id, row_number() OVER (ORDER BY score DESC) AS rank
                            FROM (SELECT c.id, ts_rank_cd(c.content_tsv, q) AS score
                                  FROM document_chunks c,
                                       -- any word of the question may match (OR); chunks matching more words rank higher
                                       to_tsquery('simple', replace(plainto_tsquery('english', ?)::text, '&', '|')) q
                                  WHERE c.workspace_id = ? AND c.content_tsv @@ q
                                  ORDER BY score DESC LIMIT ?) matches
                        )
                        SELECT c.id, c.document_id, d.file_name, c.page_number, c.content, s.distance,
                               k.id IS NOT NULL AS keyword_match,
                               coalesce(1.0 / (60 + s.rank), 0) + coalesce(1.0 / (60 + k.rank), 0) AS score
                        FROM (SELECT id FROM semantic UNION SELECT id FROM keyword) found
                        JOIN document_chunks c ON c.id = found.id
                        JOIN documents d ON d.id = c.document_id
                        LEFT JOIN semantic s ON s.id = c.id
                        LEFT JOIN keyword k ON k.id = c.id
                        ORDER BY score DESC""",
                (rs, rowNum) -> new SearchHit(
                        rs.getObject("id", UUID.class),
                        rs.getObject("document_id", UUID.class),
                        rs.getString("file_name"),
                        rs.getObject("page_number", Integer.class),
                        rs.getString("content"),
                        rs.getDouble("score"),
                        rs.getObject("distance", Double.class),
                        rs.getBoolean("keyword_match")),
                toVector(questionEmbedding), workspaceId, candidates, question, workspaceId, candidates);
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
