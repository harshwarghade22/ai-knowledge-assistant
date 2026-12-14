package com.assistant.model.dto.workspace;

import com.assistant.common.enums.Role;
import com.assistant.model.Membership;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@AllArgsConstructor
public class MemberResponse {

    private UUID userId;
    private String email;
    private Role role;
    private Instant joinedAt;

    public static MemberResponse from(Membership membership) {
        return new MemberResponse(
                membership.getUser().getId(),
                membership.getUser().getEmail(),
                membership.getRole(),
                membership.getCreatedAt());
    }
}
