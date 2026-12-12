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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);
    private final JwtService jwtService = new JwtService("unit-test-secret-key-with-at-least-32-chars", 60);
    private final Clock clock = Clock.fixed(Instant.parse("2030-01-01T10:00:00Z"), ZoneId.of("UTC"));

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, jwtService, clock);
    }

    @Test
    void registerSavesUserWithHashedPasswordAndUserRole() {
        when(userRepository.existsByEmail("asha@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = authService.register(new RegisterRequest("Asha", "  Asha@Example.com ", "secret123"));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertEquals("asha@example.com", saved.getEmail());
        assertEquals(Role.USER, saved.getRole());
        assertNotEquals("secret123", saved.getPasswordHash());
        assertTrue(passwordEncoder.matches("secret123", saved.getPasswordHash()));
        assertEquals(LocalDateTime.of(2030, 1, 1, 10, 0), saved.getCreatedAt());
        assertEquals("asha@example.com", response.email());
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(userRepository.existsByEmail("asha@example.com")).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> authService.register(new RegisterRequest("Asha", "asha@example.com", "secret123")));

        verify(userRepository, never()).save(any());
    }

    @Test
    void loginReturnsTokenForCorrectPassword() {
        User user = new User("Asha", "asha@example.com", passwordEncoder.encode("secret123"), Role.USER, LocalDateTime.now(clock));
        when(userRepository.findByEmail("asha@example.com")).thenReturn(Optional.of(user));

        AuthResponse response = authService.login(new LoginRequest("asha@example.com", "secret123"));

        assertEquals("Bearer", response.tokenType());
        assertEquals("asha@example.com", jwtService.extractEmail(jwtService.parseToken(response.token())));
        assertEquals("USER", jwtService.extractRole(jwtService.parseToken(response.token())));
    }

    @Test
    void loginRejectsWrongPassword() {
        User user = new User("Asha", "asha@example.com", passwordEncoder.encode("secret123"), Role.USER, LocalDateTime.now(clock));
        when(userRepository.findByEmail("asha@example.com")).thenReturn(Optional.of(user));

        assertThrows(InvalidCredentialsException.class,
                () -> authService.login(new LoginRequest("asha@example.com", "wrong-password")));
    }

    @Test
    void loginRejectsUnknownEmailWithSameError() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        InvalidCredentialsException ex = assertThrows(InvalidCredentialsException.class,
                () -> authService.login(new LoginRequest("nobody@example.com", "secret123")));

        assertEquals("Invalid email or password", ex.getMessage());
    }
}
