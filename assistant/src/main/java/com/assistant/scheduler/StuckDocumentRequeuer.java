package com.assistant.scheduler;

import com.assistant.common.enums.DocumentStatus;
import com.assistant.model.Document;
import com.assistant.repository.DocumentRepository;
import com.assistant.service.IngestionPublisher;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.TimeUnit;

/**
 * Re-sends ingestion jobs for documents still QUEUED long after upload, e.g. because RabbitMQ was
 * down when they were uploaded. Runs in the API, not the worker. Duplicate messages are harmless:
 * ingestion skips READY documents and replaces chunks instead of adding them.
 */
@Slf4j
@Component
@Profile("!worker")
@RequiredArgsConstructor
public class StuckDocumentRequeuer {

    static final Duration STUCK_AFTER = Duration.ofMinutes(10);

    private final DocumentRepository documentRepository;
    private final IngestionPublisher ingestionPublisher;

    // shortcut: a long backlog in the queue also counts as "stuck" and gets re-sent every 10 minutes; track a published flag if that happens
    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.MINUTES)
    public void requeueStuckDocuments() {
        for (Document document : documentRepository.findTop100ByStatusAndUpdatedAtBefore(
                DocumentStatus.QUEUED, Instant.now().minus(STUCK_AFTER))) {
            if (ingestionPublisher.publish(document.getId(), document.getWorkspaceId())) {
                document.setUpdatedAt(Instant.now()); // restarts the 10-minute clock
                documentRepository.save(document);
                log.info("Re-queued stuck document {}", document.getId());
            }
        }
    }
}
