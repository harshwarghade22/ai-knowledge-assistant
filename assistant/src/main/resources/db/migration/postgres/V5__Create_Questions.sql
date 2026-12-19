-- Every question asked, with its answer, cost and speed; citations list the sources the answer used.
-- Citations copy the file name, page and snippet, so history still reads correctly after a
-- document is re-ingested (new chunk IDs) or deleted.

CREATE TABLE questions (
    id                UUID        PRIMARY KEY,
    workspace_id      UUID        NOT NULL REFERENCES workspaces (id) ON DELETE CASCADE,
    user_id           UUID        REFERENCES users (id) ON DELETE SET NULL,
    question          TEXT        NOT NULL,
    answer            TEXT        NOT NULL,
    cached            BOOLEAN     NOT NULL,
    latency_ms        BIGINT      NOT NULL,
    prompt_tokens     INT         NOT NULL,
    completion_tokens INT         NOT NULL,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_questions_workspace_created ON questions (workspace_id, created_at DESC);

CREATE TABLE citations (
    question_id UUID         NOT NULL REFERENCES questions (id) ON DELETE CASCADE,
    rank        INT          NOT NULL,
    chunk_id    UUID         REFERENCES document_chunks (id) ON DELETE SET NULL,
    document_id UUID         REFERENCES documents (id) ON DELETE SET NULL,
    file_name   VARCHAR(255) NOT NULL,
    page_number INT,
    snippet     TEXT         NOT NULL,
    PRIMARY KEY (question_id, rank)
);
