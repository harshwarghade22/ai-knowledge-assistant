package com.assistant.common.enums;

/** Where a document is in the ingestion pipeline. */
public enum DocumentStatus {
    /** Stored and waiting for the worker. */
    QUEUED,
    /** The worker is extracting, chunking and embedding it. */
    PROCESSING,
    /** Chunks and vectors are stored; it can be searched. */
    READY,
    /** Ingestion gave up; see failure_reason. */
    FAILED
}
