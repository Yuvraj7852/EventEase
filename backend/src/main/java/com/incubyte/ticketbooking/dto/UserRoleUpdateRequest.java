package com.incubyte.ticketbooking.dto;

import com.incubyte.ticketbooking.entity.Role;
import jakarta.validation.constraints.NotNull;

public record UserRoleUpdateRequest(
        @NotNull(message = "Role is required")
        Role role) {
}
