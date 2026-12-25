package com.syfe.finance.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Public account registration and login plus authenticated logout. */
@RestController
@RequestMapping("/api/auth")
class AuthController {
    private final RegistrationService registration;
    private final SessionService sessions;

    AuthController(RegistrationService registration, SessionService sessions) {
        this.registration = registration;
        this.sessions = sessions;
    }

    record RegistrationResponse(String message, long userId) {}
    record Message(String message) {}

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    RegistrationResponse register(@Valid @RequestBody RegisterRequest input) {
        return new RegistrationResponse("User registered successfully", registration.register(input));
    }

    @PostMapping("/login")
    Message login(@Valid @RequestBody LoginRequest input, HttpServletRequest request, HttpServletResponse response) {
        sessions.login(input, request, response);
        return new Message("Login successful");
    }

    @PostMapping("/logout")
    Message logout(HttpServletRequest request, HttpServletResponse response) {
        sessions.logout(request, response);
        return new Message("Logout successful");
    }
}
