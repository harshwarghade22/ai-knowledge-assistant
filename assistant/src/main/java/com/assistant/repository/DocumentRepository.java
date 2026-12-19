package com.assistant.repository;

import com.assistant.common.enums.DocumentStatus;
import com.assistant.model.Document;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Every lookup is scoped by workspace, so one team can never load another team's document. */
public interface DocumentRepository extends JpaRepository<Document, UUID> {

    Optional<Document> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    Optional<Document> findByWorkspaceIdAndContentHash(UUID workspaceId, String contentHash);

    Page<Document> findByWorkspaceId(UUID workspaceId, Pageable pageable);

    // Internal lookups for the ingestion worker and scheduler, which act on IDs from trusted messages

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<Document> findWithLockById(UUID id);

    List<Document> findTop100ByStatusAndUpdatedAtBefore(DocumentStatus status, Instant cutoff);
}
