package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.Role;
import com.incubyte.ticketbooking.entity.User;

// Note: no password field here, so a password hash can never leak in a response.
public record UserResponse(Long id, String name, String email, Role role) {

    public static UserResponse from(User user) {
        return new UserResponse(user.getId(), user.getName(), user.getEmail(), user.getRole());
    }
}
