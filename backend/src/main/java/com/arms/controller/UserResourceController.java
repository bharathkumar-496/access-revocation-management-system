package com.arms.controller;

import com.arms.dto.ResourceResponse;
import com.arms.entity.AccessStatus;
import com.arms.exception.ApiException;
import com.arms.security.AuthUser;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/**
 * A protected resource that only works while the caller's access is ACTIVE.
 * The status comes from the database (loaded by JwtAuthenticationFilter on this request),
 * so a revoke blocks the very next call even with an unexpired token.
 */
@RestController
@RequestMapping("/api/user")
@PreAuthorize("hasRole('USER')")
public class UserResourceController {

    @GetMapping("/resource")
    public ResourceResponse resource(@AuthenticationPrincipal AuthUser user) {
        if (user.accessStatus() == AccessStatus.REVOKED) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_REVOKED",
                    "Your access has been revoked. Only an admin can restore it.");
        }
        if (user.accessStatus() != AccessStatus.ACTIVE) {
            throw new ApiException(HttpStatus.FORBIDDEN, "ACCESS_NOT_GRANTED",
                    "Your access has not been granted yet. Ask an admin to grant it.");
        }
        return new ResourceResponse("Training material",
                "Welcome! Your access is active, so you can read this protected content.", Instant.now());
    }
}
