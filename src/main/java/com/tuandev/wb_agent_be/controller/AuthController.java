package com.tuandev.wb_agent_be.controller;

import com.tuandev.wb_agent_be.domain.dto.auth.AuthResponse;
import com.tuandev.wb_agent_be.domain.dto.auth.LoginRequest;
import com.tuandev.wb_agent_be.domain.dto.auth.MessageResponse;
import com.tuandev.wb_agent_be.domain.dto.auth.RegisterRequest;
import com.tuandev.wb_agent_be.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ResponseEntity<MessageResponse> register(@Valid @RequestBody RegisterRequest request) {
        UUID token = userService.registerUser(request);
        // For MVP, returning the token in response to simulate email delivery:
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(new MessageResponse("User registered successfully. Activation token: " + token));
    }

    @GetMapping("/activate")
    public ResponseEntity<MessageResponse> activate(@RequestParam("token") UUID token) {
        userService.activateUser(token);
        return ResponseEntity.ok(new MessageResponse("Account activated successfully"));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        AuthResponse response = userService.loginUser(request);
        return ResponseEntity.ok(response);
    }
}
