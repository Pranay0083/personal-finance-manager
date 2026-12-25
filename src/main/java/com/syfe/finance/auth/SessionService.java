package com.syfe.finance.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.ChangeSessionIdAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;

/** Establishes and invalidates server-side sessions. */
@Service
class SessionService {
    private final AuthenticationManager manager;
    private final SecurityContextRepository contexts;
    private final ChangeSessionIdAuthenticationStrategy rotation = new ChangeSessionIdAuthenticationStrategy();
    private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();
    private final boolean secure;

    SessionService(AuthenticationManager manager, SecurityContextRepository contexts,
                   @Value("${server.servlet.session.cookie.secure:true}") boolean secure) {
        this.manager = manager;
        this.contexts = contexts;
        this.secure = secure;
        logoutHandler.setSecurityContextRepository(contexts);
    }

    void login(LoginRequest input, HttpServletRequest request, HttpServletResponse response) {
        var credentials = UsernamePasswordAuthenticationToken.unauthenticated(input.username(), input.password());
        var authenticated = manager.authenticate(credentials);
        rotation.onAuthentication(authenticated, request, response);
        var context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authenticated);
        SecurityContextHolder.setContext(context);
        contexts.saveContext(context, request, response);
    }

    void logout(HttpServletRequest request, HttpServletResponse response) {
        logoutHandler.logout(request, response, SecurityContextHolder.getContext().getAuthentication());
        var expired = ResponseCookie.from("JSESSIONID", "").path("/").httpOnly(true)
                .secure(secure).sameSite("Lax").maxAge(0).build();
        response.addHeader(HttpHeaders.SET_COOKIE, expired.toString());
    }
}
