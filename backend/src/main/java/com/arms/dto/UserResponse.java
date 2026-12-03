package com.arms.dto;

import com.arms.entity.AccessStatus;
import com.arms.entity.Role;
import com.arms.entity.User;

import java.time.Instant;

public record UserResponse(Long id, String name, String email, Role role, AccessStatus accessStatus,
                           Instant createdAt, Instant updatedAt) {

    public static UserResponse from(User u) {
        return new UserResponse(u.getId(), u.getName(), u.getEmail(), u.getRole(), u.getAccessStatus(),
                u.getCreatedAt(), u.getUpdatedAt());
    }
}
