package com.assistant.constant;

/** RabbitMQ names for the ingestion pipeline. */
public final class QueueNames {

    private QueueNames() {
    }

    public static final String DOCUMENTS_EXCHANGE = "documents";
    public static final String INGESTION_ROUTING_KEY = "document.ingest";
    public static final String INGESTION_QUEUE = "document.ingestion";

    /** Messages that failed every retry end up here, for inspection. */
    public static final String DEAD_LETTER_EXCHANGE = "documents.dlx";
    public static final String INGESTION_DLQ = "document.ingestion.dlq";
}
