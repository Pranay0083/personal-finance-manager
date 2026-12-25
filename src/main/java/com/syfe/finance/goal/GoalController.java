package com.syfe.finance.goal;

import com.syfe.finance.auth.AccountPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Savings goals for the authenticated account. */
@RestController
@RequestMapping("/api/goals")
class GoalController {
    private final GoalService service;

    GoalController(GoalService service) {
        this.service = service;
    }

    record Goals(List<GoalResponse> goals) {}
    record Message(String message) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    GoalResponse create(@AuthenticationPrincipal AccountPrincipal owner, @Valid @RequestBody CreateGoalRequest input) {
        return service.create(owner.userId(), input);
    }

    @GetMapping
    Goals list(@AuthenticationPrincipal AccountPrincipal owner) {
        return new Goals(service.list(owner.userId()));
    }

    @GetMapping("/{id}")
    GoalResponse get(@AuthenticationPrincipal AccountPrincipal owner, @PathVariable @Positive long id) {
        return service.get(owner.userId(), id);
    }

    @PutMapping("/{id}")
    GoalResponse update(@AuthenticationPrincipal AccountPrincipal owner, @PathVariable @Positive long id,
                        @Valid @RequestBody UpdateGoalRequest input) {
        return service.update(owner.userId(), id, input);
    }

    @DeleteMapping("/{id}")
    Message delete(@AuthenticationPrincipal AccountPrincipal owner, @PathVariable @Positive long id) {
        service.delete(owner.userId(), id);
        return new Message("Goal deleted successfully");
    }
}
