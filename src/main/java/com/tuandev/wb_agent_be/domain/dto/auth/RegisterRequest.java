package com.tuandev.wb_agent_be.domain.dto.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;
import lombok.ToString;

@Data
@ToString(exclude = "password")
public class RegisterRequest {
    @NotBlank
    @Email
    private String email;

    @NotBlank
    private String password;
}
