package com.assistant.model.dto.workspace;

import com.assistant.common.enums.Role;
import com.assistant.model.Membership;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/** A workspace as seen by one user, including that user's role in it. */
@Getter
@AllArgsConstructor
public class WorkspaceResponse {

    private UUID id;
    private String name;
    private Role role;
    private Instant createdAt;

    public static WorkspaceResponse from(Membership membership) {
        return new WorkspaceResponse(
                membership.getWorkspace().getId(),
                membership.getWorkspace().getName(),
                membership.getRole(),
                membership.getWorkspace().getCreatedAt());
    }
}
