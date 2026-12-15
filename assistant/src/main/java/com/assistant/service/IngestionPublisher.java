package com.assistant.service;

import com.assistant.constant.QueueNames;
import com.assistant.model.dto.document.IngestionMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;

import java.util.UUID;

/** Puts documents on the ingestion queue for the worker. */
@Slf4j
@Service
@RequiredArgsConstructor
public class IngestionPublisher {

    private final RabbitTemplate rabbitTemplate;

    /**
     * Returns false instead of throwing when RabbitMQ is unreachable: the document is already
     * stored and saved as QUEUED, so the upload itself succeeded and the job can be re-sent later.
     */
    public boolean publish(UUID documentId, UUID workspaceId) {
        try {
            rabbitTemplate.convertAndSend(QueueNames.DOCUMENTS_EXCHANGE, QueueNames.INGESTION_ROUTING_KEY,
                    new IngestionMessage(documentId, workspaceId));
            return true;
        } catch (AmqpException ex) {
            log.error("Could not queue document {} for ingestion; it stays QUEUED", documentId, ex);
            return false;
        }
    }
}
