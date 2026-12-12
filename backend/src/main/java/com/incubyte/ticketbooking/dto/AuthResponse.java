package com.incubyte.ticketbooking.dto;

public record AuthResponse(String token, String tokenType, long expiresInMinutes, UserResponse user) {
}
