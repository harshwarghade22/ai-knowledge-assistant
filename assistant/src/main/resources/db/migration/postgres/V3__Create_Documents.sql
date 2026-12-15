-- Uploaded documents. The original file lives in object storage under storage_key;
-- this row holds its details and ingestion status.

CREATE TABLE documents (
    id             UUID         PRIMARY KEY,
    workspace_id   UUID         NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    file_name      VARCHAR(255) NOT NULL,
    content_type   VARCHAR(100) NOT NULL,
    storage_key    VARCHAR(600) NOT NULL,
    size_bytes     BIGINT       NOT NULL,
    content_hash   CHAR(64)     NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    failure_reason VARCHAR(1000),
    uploaded_by    UUID         REFERENCES users (id) ON DELETE SET NULL,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    -- The same file can't be uploaded twice into one workspace, whatever its name
    CONSTRAINT uk_documents_workspace_hash UNIQUE (workspace_id, content_hash),
    CONSTRAINT ck_documents_status CHECK (status IN ('QUEUED', 'PROCESSING', 'READY', 'FAILED'))
);

CREATE INDEX idx_documents_workspace_created ON documents (workspace_id, created_at DESC);
