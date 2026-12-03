package com.arms.service;

import com.arms.dto.HistoryResponse;
import com.arms.dto.UserResponse;
import com.arms.entity.AccessAction;
import com.arms.entity.AccessHistory;
import com.arms.entity.AccessStatus;
import com.arms.entity.Role;
import com.arms.entity.User;
import com.arms.exception.ApiException;
import com.arms.repository.AccessHistoryRepository;
import com.arms.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * The only place that changes a user's access status. Every method requires ADMIN,
 * both here and at the route level in SecurityConfig.
 */
@Service
@PreAuthorize("hasRole('ADMIN')")
public class AccessService {

    private final UserRepository userRepository;
    private final AccessHistoryRepository historyRepository;

    public AccessService(UserRepository userRepository, AccessHistoryRepository historyRepository) {
        this.userRepository = userRepository;
        this.historyRepository = historyRepository;
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {
        return userRepository.findAllByOrderByIdAsc().stream().map(UserResponse::from).toList();
    }

    @Transactional
    public UserResponse grant(Long userId, Long adminId, String reason) {
        return change(userId, adminId, AccessStatus.ACTIVE, AccessAction.GRANTED, reason);
    }

    @Transactional
    public UserResponse revoke(Long userId, Long adminId, String reason) {
        return change(userId, adminId, AccessStatus.REVOKED, AccessAction.REVOKED, reason);
    }

    @Transactional(readOnly = true)
    public List<HistoryResponse> history(Long userId) {
        List<AccessHistory> rows = userId == null
                ? historyRepository.findAllWithUsers()
                : historyRepository.findByUserIdWithUsers(userId);
        return rows.stream().map(HistoryResponse::from).toList();
    }

    /** Status change and history row are written in one transaction, so history can never drift from status. */
    private UserResponse change(Long userId, Long adminId, AccessStatus newStatus, AccessAction action, String reason) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User not found"));
        if (target.getRole() != Role.USER) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NOT_A_USER", "Access can only be changed for USER accounts");
        }
        if (target.getAccessStatus() == newStatus) {
            throw new ApiException(HttpStatus.CONFLICT, "NO_CHANGE", "Access is already " + newStatus);
        }
        User admin = userRepository.getReferenceById(adminId);

        target.setAccessStatus(newStatus);
        userRepository.saveAndFlush(target);
        String cleanReason = reason == null || reason.isBlank() ? null : reason.trim();
        historyRepository.save(new AccessHistory(target, action, admin, cleanReason));
        return UserResponse.from(target);
    }
}
