package com.syfe.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** An immutable record of goal creation or a change to its target. */
@Entity
@Table(name = "savings_goal_history")
public class SavingsGoalHistory extends PersistentEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "goal_id", nullable = false, updatable = false)
    private SavingsGoal goal;

    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false)
    private GoalEventType eventType;

    @Column(name = "old_target_amount", updatable = false, precision = 19, scale = 2)
    private BigDecimal oldTargetAmount;

    @Column(name = "new_target_amount", nullable = false, updatable = false, precision = 19, scale = 2)
    private BigDecimal newTargetAmount;

    @Column(name = "old_target_date", updatable = false)
    private LocalDate oldTargetDate;

    @Column(name = "new_target_date", nullable = false, updatable = false)
    private LocalDate newTargetDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected SavingsGoalHistory() {
    }

    /** Creates a new savings goal history from validated values. */
    public SavingsGoalHistory(SavingsGoal goal,
                              GoalEventType eventType,
                              BigDecimal oldTargetAmount,
                              BigDecimal newTargetAmount,
                              LocalDate oldTargetDate,
                              LocalDate newTargetDate,
                              Instant createdAt) {
        this.goal = goal;
        this.eventType = eventType;
        this.oldTargetAmount = oldTargetAmount;
        this.newTargetAmount = newTargetAmount;
        this.oldTargetDate = oldTargetDate;
        this.newTargetDate = newTargetDate;
        this.createdAt = createdAt;
    }

    /** @return the goal */
    public SavingsGoal getGoal() {
        return goal;
    }

    /** @return the event type */
    public GoalEventType getEventType() {
        return eventType;
    }

    /** @return the old target amount */
    public BigDecimal getOldTargetAmount() {
        return oldTargetAmount;
    }

    /** @return the new target amount */
    public BigDecimal getNewTargetAmount() {
        return newTargetAmount;
    }

    /** @return the old target date */
    public LocalDate getOldTargetDate() {
        return oldTargetDate;
    }

    /** @return the new target date */
    public LocalDate getNewTargetDate() {
        return newTargetDate;
    }

    /** @return the created at */
    public Instant getCreatedAt() {
        return createdAt;
    }
}
