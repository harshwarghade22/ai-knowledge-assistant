package com.assistant.listener;

import com.assistant.constant.QueueNames;
import com.assistant.model.dto.document.IngestionMessage;
import com.assistant.service.IngestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Consumes ingestion jobs. Runs in the worker, and in the local profile so one process is enough on a laptop.
 * A thrown exception is retried (see spring.rabbitmq.listener.simple.retry.*), then handed to
 * {@link IngestionFailureRecoverer}.
 */
@Component
@Profile({"worker", "local"})
@RequiredArgsConstructor
public class IngestionListener {

    private final IngestionService ingestionService;

    @RabbitListener(queues = QueueNames.INGESTION_QUEUE)
    public void onMessage(IngestionMessage message) {
        ingestionService.ingest(message.getDocumentId());
    }
}
