package com.syfe.finance.goal;

import com.syfe.finance.api.ApiException;
import com.syfe.finance.auth.UserRepository;
import com.syfe.finance.domain.GoalEventType;
import com.syfe.finance.domain.SavingsGoal;
import com.syfe.finance.domain.SavingsGoalHistory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GoalServiceTest {
    private final Clock clock = Clock.fixed(Instant.parse("2026-01-01T00:00:00Z"), ZoneOffset.UTC);
    private final LocalDate today = LocalDate.now(clock);
    private final LocalDate deadline = today.plusYears(1);
    private final BigDecimal target = new BigDecimal("300.00");
    private final GoalRepository goals = mock(GoalRepository.class);
    private final GoalHistoryRepository history = mock(GoalHistoryRepository.class);
    private final UserRepository accounts = mock(UserRepository.class);
    private final GoalProgressRepository progress = mock(GoalProgressRepository.class);
    private final GoalProgressCalculator calculator = new GoalProgressCalculator();
    private final GoalService service = new GoalService(goals, history, accounts, progress, calculator, clock);

    private GoalProgressRepository.Row row(long id, String net) {
        return new GoalProgressRepository.Row(id, "Trip", target, deadline, today, new BigDecimal(net));
    }

    @ParameterizedTest
    @CsvSource({"0,0,300", "-100,-33.33,400", "200,66.67,100", "300,100,0", "450,150,0"})
    void keepsSignedProgressAndFloorsOnlyRemaining(String net, String percentage, String remaining) {
        var result = calculator.calculate(row(1, net));
        assertThat(result.currentProgress()).isEqualByComparingTo(net);
        assertThat(result.progressPercentage()).isEqualByComparingTo(percentage);
        assertThat(result.remainingAmount()).isEqualByComparingTo(remaining);
    }

    @Test
    void roundsHalfUpWithoutIntermediateRounding() {
        var value = new GoalProgressRepository.Row(1, "Test", new BigDecimal("800"), deadline, today, BigDecimal.ONE);
        assertThat(calculator.calculate(value).progressPercentage()).isEqualByComparingTo("0.13");
    }

    @Test
    void listUsesOneBatchedRead() {
        when(progress.read(1, null, today)).thenReturn(List.of(row(1, "12"), row(2, "3")));
        assertThat(service.list(1)).extracting(GoalResponse::id).containsExactly(1L, 2L);
        verify(progress, only()).read(1, null, today);
    }

    @Test
    void creationUsesUtcAndRecordsInitialTarget() {
        when(goals.saveAndFlush(any())).thenAnswer(call -> {
            SavingsGoal saved = call.getArgument(0);
            assertThat(saved.getStartDate()).isEqualTo(today);
            assertThat(saved.getGoalName()).isEqualTo("Trip");
            ReflectionTestUtils.setField(saved, "id", 9L);
            return saved;
        });
        when(progress.read(1, 9L, today)).thenReturn(List.of(row(9, "0")));
        service.create(1, new CreateGoalRequest(" Trip ", target, deadline, null));
        var event = ArgumentCaptor.forClass(SavingsGoalHistory.class);
        verify(history).save(event.capture());
        assertThat(event.getValue().getEventType()).isEqualTo(GoalEventType.CREATED);
        assertThat(event.getValue().getOldTargetDate()).isNull();
        assertThat(event.getValue().getNewTargetAmount()).isEqualTo(target);
        assertThat(event.getValue().getCreatedAt()).isEqualTo(clock.instant());
    }

    @Test
    void rejectsPastOrMisorderedDatesBeforeSaving() {
        for (var input : List.of(new CreateGoalRequest("Trip", target, today, today.minusDays(1)),
                new CreateGoalRequest("Trip", target, deadline, deadline.plusDays(1)))) {
            assertThatThrownBy(() -> service.create(1, input)).isInstanceOf(ApiException.class);
        }
        verifyNoInteractions(goals, history);
    }

    @Test
    void updatesBothFieldsOnceAndSkipsNumericallyEqualTargets() {
        var existing = new SavingsGoal(null, "Trip", target, today, deadline);
        when(goals.findByIdAndUserId(9, 1)).thenReturn(Optional.of(existing));
        when(progress.read(1, 9L, today)).thenReturn(List.of(row(9, "0")));
        var input = new UpdateGoalRequest();
        input.targetAmount = new BigDecimal("300");
        service.update(1, 9, input);
        verifyNoInteractions(history);
        input.targetAmount = BigDecimal.TEN;
        input.targetDate = deadline.plusDays(1);
        service.update(1, 9, input);
        var event = ArgumentCaptor.forClass(SavingsGoalHistory.class);
        verify(history).save(event.capture());
        assertThat(event.getValue().getEventType()).isEqualTo(GoalEventType.UPDATED);
        assertThat(event.getValue().getOldTargetAmount()).isEqualTo(target);
        assertThat(event.getValue().getNewTargetDate()).isEqualTo(input.targetDate);
    }

    @Test
    void deletionRequiresAnOwnedGoal() {
        var existing = new SavingsGoal(null, "Trip", target, today, deadline);
        when(goals.findByIdAndUserId(9, 1)).thenReturn(Optional.of(existing));
        when(goals.existsById(9L)).thenReturn(true);
        assertThatThrownBy(() -> service.delete(2, 9)).hasMessage("Access denied");
        assertThatThrownBy(() -> service.get(1, 42)).hasMessage("Goal not found");
        service.delete(1, 9);
        verify(goals).delete(existing);
    }
}
