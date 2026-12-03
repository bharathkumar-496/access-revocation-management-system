package com.arms.security;

import com.arms.entity.AccessStatus;
import com.arms.entity.Role;
import com.arms.entity.User;

/** The authenticated principal, built from the database row on each request. */
public record AuthUser(Long id, String email, Role role, AccessStatus accessStatus) {

    public static AuthUser from(User u) {
        return new AuthUser(u.getId(), u.getEmail(), u.getRole(), u.getAccessStatus());
    }
}
