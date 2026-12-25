package com.syfe.finance.goal;

import com.syfe.finance.api.ApiException;
import com.syfe.finance.auth.UserRepository;
import com.syfe.finance.domain.SavingsGoal;
import com.syfe.finance.domain.SavingsGoalHistory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import static com.syfe.finance.domain.GoalEventType.CREATED;
import static com.syfe.finance.domain.GoalEventType.UPDATED;
import static org.springframework.http.HttpStatus.FORBIDDEN;
import static org.springframework.http.HttpStatus.NOT_FOUND;

/** Commits target changes and their before/after history together. */
@Service
@Transactional
class GoalService {
    private final GoalRepository goals;
    private final GoalHistoryRepository history;
    private final UserRepository users;
    private final GoalProgressRepository progress;
    private final GoalProgressCalculator calculator;
    private final Clock clock;

    GoalService(GoalRepository goals, GoalHistoryRepository history, UserRepository users,
                GoalProgressRepository progress, GoalProgressCalculator calculator, Clock clock) {
        this.goals = goals;
        this.history = history;
        this.users = users;
        this.progress = progress;
        this.calculator = calculator;
        this.clock = clock;
    }

    GoalResponse create(long owner, CreateGoalRequest input) {
        var today = LocalDate.now(clock);
        var start = input.startDate() == null ? today : input.startDate();
        validateDate(input.targetDate(), start, today);
        var goal = goals.saveAndFlush(new SavingsGoal(users.getReferenceById(owner), input.goalName().strip(),
                input.targetAmount(), start, input.targetDate()));
        history.save(new SavingsGoalHistory(goal, CREATED, null, goal.getTargetAmount(),
                null, goal.getTargetDate(), clock.instant()));
        return get(owner, goal.getId());
    }

    @Transactional(readOnly = true)
    List<GoalResponse> list(long owner) {
        return progress.read(owner, null, LocalDate.now(clock)).stream().map(calculator::calculate).toList();
    }

    @Transactional(readOnly = true)
    GoalResponse get(long owner, long id) {
        return progress.read(owner, id, LocalDate.now(clock)).stream().findFirst()
                .map(calculator::calculate).orElseThrow(() -> unavailable(id));
    }

    GoalResponse update(long owner, long id, UpdateGoalRequest input) {
        var goal = lock(owner, id);
        var oldAmount = goal.getTargetAmount();
        var oldDate = goal.getTargetDate();
        var amount = input.targetAmount == null ? oldAmount : input.targetAmount;
        var date = input.targetDate == null ? oldDate : input.targetDate;
        if (input.targetDate != null) validateDate(date, goal.getStartDate(), LocalDate.now(clock));
        if (oldAmount.compareTo(amount) != 0 || !oldDate.equals(date)) {
            goal.reviseTarget(amount, date);
            goals.flush();
            history.save(new SavingsGoalHistory(goal, UPDATED, oldAmount, amount, oldDate, date, clock.instant()));
        }
        return get(owner, id);
    }

    void delete(long owner, long id) {
        goals.delete(lock(owner, id));
    }

    private SavingsGoal lock(long owner, long id) {
        return goals.findByIdAndUserId(id, owner).orElseThrow(() -> unavailable(id));
    }

    private ApiException unavailable(long id) {
        return goals.existsById(id) ? new ApiException(FORBIDDEN, "Access denied")
                : new ApiException(NOT_FOUND, "Goal not found");
    }

    private void validateDate(LocalDate date, LocalDate start, LocalDate today) {
        if (!date.isAfter(today) || !date.isAfter(start)) {
            throw ApiException.invalid("targetDate", "Must be after today and the start date");
        }
    }
}
