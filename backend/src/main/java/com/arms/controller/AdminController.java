package com.arms.controller;

import com.arms.dto.AccessChangeRequest;
import com.arms.dto.HistoryResponse;
import com.arms.dto.UserResponse;
import com.arms.security.AuthUser;
import com.arms.service.AccessService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AccessService accessService;

    public AdminController(AccessService accessService) {
        this.accessService = accessService;
    }

    @GetMapping("/users")
    public List<UserResponse> users() {
        return accessService.listUsers();
    }

    @PutMapping("/users/{id}/grant")
    public UserResponse grant(@PathVariable Long id, @AuthenticationPrincipal AuthUser admin,
                              @Valid @RequestBody(required = false) AccessChangeRequest body) {
        return accessService.grant(id, admin.id(), body == null ? null : body.reason());
    }

    @PutMapping("/users/{id}/revoke")
    public UserResponse revoke(@PathVariable Long id, @AuthenticationPrincipal AuthUser admin,
                               @Valid @RequestBody(required = false) AccessChangeRequest body) {
        return accessService.revoke(id, admin.id(), body == null ? null : body.reason());
    }

    @GetMapping("/history")
    public List<HistoryResponse> history(@RequestParam(required = false) Long userId) {
        return accessService.history(userId);
    }
}
