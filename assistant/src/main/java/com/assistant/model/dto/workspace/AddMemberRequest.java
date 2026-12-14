package com.assistant.model.dto.workspace;

import com.assistant.common.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AddMemberRequest {

    /** The user must already have registered. */
    @NotBlank
    @Email
    private String email;

    /** Defaults to MEMBER when left out. */
    private Role role = Role.MEMBER;
}
