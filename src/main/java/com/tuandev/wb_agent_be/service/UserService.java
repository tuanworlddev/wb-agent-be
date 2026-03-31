package com.tuandev.wb_agent_be.service;

import com.tuandev.wb_agent_be.domain.dto.auth.AuthResponse;
import com.tuandev.wb_agent_be.domain.dto.auth.LoginRequest;
import com.tuandev.wb_agent_be.domain.dto.auth.RegisterRequest;
import com.tuandev.wb_agent_be.domain.entity.UserRole;
import com.tuandev.wb_agent_be.domain.entity.UserStatus;
import com.tuandev.wb_agent_be.domain.entity.WbActivationTokenEntity;
import com.tuandev.wb_agent_be.domain.entity.WbUserEntity;
import com.tuandev.wb_agent_be.domain.repository.WbActivationTokenRepository;
import com.tuandev.wb_agent_be.domain.repository.WbUserRepository;
import com.tuandev.wb_agent_be.security.JwtUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class UserService {

    private final WbUserRepository userRepository;
    private final WbActivationTokenRepository tokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;

    @Transactional
    public UUID registerUser(RegisterRequest request) {
        if (userRepository.findByEmail(request.getEmail()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Email is already in use");
        }

        WbUserEntity user = WbUserEntity.builder()
                .email(request.getEmail())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .role(UserRole.ROLE_SELLER)
                .status(UserStatus.PENDING)
                .build();
        userRepository.save(user);

        WbActivationTokenEntity token = WbActivationTokenEntity.builder()
                .tokenId(UUID.randomUUID())
                .user(user)
                .expiresAt(OffsetDateTime.now().plusHours(24))
                .build();
        tokenRepository.save(token);

        return token.getTokenId();
    }

    @Transactional
    public void activateUser(UUID tokenStr) {
        WbActivationTokenEntity token = tokenRepository.findById(tokenStr)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Token not found"));

        if (token.getExpiresAt().isBefore(OffsetDateTime.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Token expired");
        }

        WbUserEntity user = token.getUser();
        user.setStatus(UserStatus.ACTIVE);
        userRepository.save(user);

        tokenRepository.delete(token);
    }

    public AuthResponse loginUser(LoginRequest request) {
        WbUserEntity user = userRepository.findByEmail(request.getEmail())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bad credentials"));

        if (!passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Bad credentials");
        }

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Account not activated");
        }

        String token = jwtUtils.generateJwtToken(user.getEmail(), user.getUserId(), user.getRole().name());
        return new AuthResponse(token);
    }
}
