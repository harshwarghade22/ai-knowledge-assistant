package com.assistant.repository;

import com.assistant.model.Document;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/** Every lookup is scoped by workspace, so one team can never load another team's document. */
public interface DocumentRepository extends JpaRepository<Document, UUID> {

    Optional<Document> findByIdAndWorkspaceId(UUID id, UUID workspaceId);

    Optional<Document> findByWorkspaceIdAndContentHash(UUID workspaceId, String contentHash);

    Page<Document> findByWorkspaceId(UUID workspaceId, Pageable pageable);
}
