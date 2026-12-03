package com.arms.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;

@Entity
@Table(name = "access_history", indexes = @Index(name = "idx_history_user", columnList = "user_id"))
public class AccessHistory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** The user whose access changed. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private AccessAction action;

    /** The admin who made the change. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "performed_by", nullable = false)
    private User performedBy;

    @Column(length = 500)
    private String reason;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected AccessHistory() {
    }

    public AccessHistory(User user, AccessAction action, User performedBy, String reason) {
        this.user = user;
        this.action = action;
        this.performedBy = performedBy;
        this.reason = reason;
    }

    public Long getId() { return id; }
    public User getUser() { return user; }
    public AccessAction getAction() { return action; }
    public User getPerformedBy() { return performedBy; }
    public String getReason() { return reason; }
    public Instant getCreatedAt() { return createdAt; }
}
