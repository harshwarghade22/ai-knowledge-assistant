package com.assistant.listener;

import com.assistant.model.dto.document.IngestionMessage;
import com.assistant.service.IngestionService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.rabbit.retry.MessageRecoverer;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;

/**
 * Called by Spring once a message has used up its retries: marks the document FAILED with the
 * reason, then rejects the message so RabbitMQ moves it to the dead-letter queue for inspection.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class IngestionFailureRecoverer implements MessageRecoverer {

    private final IngestionService ingestionService;
    private final JsonMapper jsonMapper;

    @Override
    public void recover(Message message, Throwable cause) {
        try {
            // Read the body as our own type: the generic converter trusts no class named in message headers
            IngestionMessage job = jsonMapper.readValue(message.getBody(), IngestionMessage.class);
            Throwable root = NestedExceptionUtils.getMostSpecificCause(cause);
            ingestionService.markFailed(job.getDocumentId(),
                    "Ingestion failed after retries: " + root.getClass().getSimpleName() + ": " + root.getMessage());
        } catch (RuntimeException ex) {
            log.error("Could not mark document failed for dead-lettered message", ex);
        }
        throw new AmqpRejectAndDontRequeueException("Ingestion failed after retries", cause);
    }
}
