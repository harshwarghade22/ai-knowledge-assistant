-- Searchable pieces of a document's text. Each chunk has an embedding for meaning-based search
-- and a tsvector for keyword search; Phase 4 combines both (hybrid search).
-- vector(768) matches the nomic-embed-text model: changing models means a new migration and re-ingestion.

CREATE TABLE document_chunks (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id  UUID        NOT NULL REFERENCES documents (id) ON DELETE CASCADE,
    workspace_id UUID        NOT NULL,
    chunk_index  INT         NOT NULL,
    page_number  INT,
    content      TEXT        NOT NULL,
    embedding    vector(768) NOT NULL,
    content_tsv  tsvector    GENERATED ALWAYS AS (to_tsvector('english', content)) STORED,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_document_chunks_document_index UNIQUE (document_id, chunk_index)
);

CREATE INDEX idx_document_chunks_embedding ON document_chunks USING hnsw (embedding vector_cosine_ops);
CREATE INDEX idx_document_chunks_tsv ON document_chunks USING gin (content_tsv);
CREATE INDEX idx_document_chunks_workspace ON document_chunks (workspace_id);
