package com.assistant.model.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class RegisterRequest {

    @NotBlank
    @Email
    @Size(max = 320)
    private String email;

    /** BCrypt only uses the first 72 bytes, so longer passwords are rejected rather than silently cut. */
    @NotBlank
    @Size(min = 8, max = 72)
    private String password;
}
