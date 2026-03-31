package com.tuandev.wb_agent_be.domain.dto.auth;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.ToString;

@Data
@AllArgsConstructor
@ToString(exclude = "token")
public class AuthResponse {
    private String token;
}
