package com.incubyte.ticketbooking.service;

import com.incubyte.ticketbooking.dto.AuthResponse;
import com.incubyte.ticketbooking.dto.LoginRequest;
import com.incubyte.ticketbooking.dto.RegisterRequest;
import com.incubyte.ticketbooking.dto.UserResponse;
import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;
import com.incubyte.ticketbooking.exception.ConflictException;
import com.incubyte.ticketbooking.exception.InvalidCredentialsException;
import com.incubyte.ticketbooking.repository.UserRepository;
import com.incubyte.ticketbooking.security.JwtService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final Clock clock;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService, Clock clock) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.clock = clock;
    }

    @Transactional
    public UserResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("An account with this email already exists");
        }
        String passwordHash = passwordEncoder.encode(request.password());
        // Public registration always creates a normal USER. Nobody can make themselves ADMIN.
        User user = new User(request.name().trim(), email, passwordHash, Role.USER, LocalDateTime.now(clock));
        User saved = userRepository.save(user);
        return UserResponse.from(saved);
    }

    @Transactional(readOnly = true)
    public AuthResponse login(LoginRequest request) {
        Optional<User> found = userRepository.findByEmail(normalizeEmail(request.email()));
        // Same message for "no such email" and "wrong password", so attackers cannot guess which emails exist.
        if (found.isEmpty() || !passwordEncoder.matches(request.password(), found.get().getPasswordHash())) {
            throw new InvalidCredentialsException("Invalid email or password");
        }
        User user = found.get();
        String token = jwtService.generateToken(user.getEmail(), user.getRole());
        return new AuthResponse(token, "Bearer", jwtService.getExpirationMinutes(), UserResponse.from(user));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase();
    }
}
