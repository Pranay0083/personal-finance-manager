package com.syfe.finance.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.LocalDate;

/** An independent savings target with a fixed start date. */
@Entity
@Table(name = "savings_goal")
public class SavingsGoal extends PersistentEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private AppUser user;

    @Column(name = "goal_name", nullable = false, updatable = false)
    private String goalName;

    @Column(name = "target_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal targetAmount;

    @Column(name = "start_date", nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(name = "target_date", nullable = false)
    private LocalDate targetDate;

    protected SavingsGoal() {
    }

    /** Creates a new savings goal from validated values. */
    public SavingsGoal(AppUser user,
                       String goalName,
                       BigDecimal targetAmount,
                       LocalDate startDate,
                       LocalDate targetDate) {
        this.user = user;
        this.goalName = goalName;
        this.targetAmount = targetAmount;
        this.startDate = startDate;
        this.targetDate = targetDate;
    }

    /** @return the owning account */
    public AppUser getUser() {
        return user;
    }

    /** @return the goal name */
    public String getGoalName() {
        return goalName;
    }

    /** @return the target amount */
    public BigDecimal getTargetAmount() {
        return targetAmount;
    }

    /** @return the start date */
    public LocalDate getStartDate() {
        return startDate;
    }

    /** @return the target date */
    public LocalDate getTargetDate() {
        return targetDate;
    }

    /** Replaces the target while preserving the goal name and start date. */
    public void reviseTarget(BigDecimal amount, LocalDate date) {
        this.targetAmount = amount;
        this.targetDate = date;
    }
}
