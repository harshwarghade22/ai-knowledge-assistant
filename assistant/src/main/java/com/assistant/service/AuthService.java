package com.assistant.service;

import com.assistant.exception.ApiException;
import com.assistant.exception.ErrorCode;
import com.assistant.model.User;
import com.assistant.model.dto.auth.LoginRequest;
import com.assistant.model.dto.auth.RegisterRequest;
import com.assistant.model.dto.auth.TokenResponse;
import com.assistant.model.dto.auth.UserResponse;
import com.assistant.repository.UserRepository;
import com.assistant.security.TokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    /** Off on the public demo, where accounts are created by the owner. */
    @Value("${app.registration-enabled:true}")
    private boolean registrationEnabled;

    @Transactional
    public UserResponse register(RegisterRequest request) {
        if (!registrationEnabled) {
            throw new ApiException(ErrorCode.REGISTRATION_CLOSED);
        }
        String email = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmail(email)) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_REGISTERED);
        }
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        try {
            return UserResponse.from(userRepository.saveAndFlush(user));
        } catch (DataIntegrityViolationException ex) {
            // Two registrations with the same email at the same moment: the unique constraint wins
            throw new ApiException(ErrorCode.EMAIL_ALREADY_REGISTERED);
        }
    }

    @Transactional(readOnly = true)
    public TokenResponse login(LoginRequest request) {
        User user = userRepository.findByEmail(normalizeEmail(request.getEmail()))
                .filter(u -> passwordEncoder.matches(request.getPassword(), u.getPasswordHash()))
                // Same error for unknown email and wrong password, so emails can't be probed
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_CREDENTIALS));
        return tokenService.issueTokens(user);
    }

    @Transactional(readOnly = true)
    public TokenResponse refresh(String refreshToken) {
        UUID userId = tokenService.readRefreshToken(refreshToken);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_REFRESH_TOKEN));
        return tokenService.issueTokens(user);
    }

    static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
