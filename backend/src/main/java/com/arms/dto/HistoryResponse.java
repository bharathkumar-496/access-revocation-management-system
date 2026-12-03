package com.arms.dto;

import com.arms.entity.AccessAction;
import com.arms.entity.AccessHistory;

import java.time.Instant;

public record HistoryResponse(Long id, Long userId, String userName, String userEmail, AccessAction action,
                              Long performedById, String performedByName, String performedByEmail,
                              String reason, Instant createdAt) {

    public static HistoryResponse from(AccessHistory h) {
        return new HistoryResponse(h.getId(), h.getUser().getId(), h.getUser().getName(), h.getUser().getEmail(),
                h.getAction(), h.getPerformedBy().getId(), h.getPerformedBy().getName(),
                h.getPerformedBy().getEmail(), h.getReason(), h.getCreatedAt());
    }
}
