package com.assistant.repository;

import com.assistant.model.Membership;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface MembershipRepository extends JpaRepository<Membership, UUID> {

    /** The user's role in one workspace; empty when they are not a member. */
    Optional<Membership> findByUserIdAndWorkspaceId(UUID userId, UUID workspaceId);

    boolean existsByUserIdAndWorkspaceId(UUID userId, UUID workspaceId);

    /** All workspaces the user belongs to, with each workspace loaded in the same query. */
    @EntityGraph(attributePaths = "workspace")
    List<Membership> findByUserIdOrderByCreatedAtAsc(UUID userId);

    /** All members of a workspace, with each user loaded in the same query. */
    @EntityGraph(attributePaths = "user")
    List<Membership> findByWorkspaceIdOrderByCreatedAtAsc(UUID workspaceId);
}
