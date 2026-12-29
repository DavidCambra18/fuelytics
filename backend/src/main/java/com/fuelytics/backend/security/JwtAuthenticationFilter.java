package com.fuelytics.backend.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Collections;
import com.fuelytics.backend.repository.UserRepository;
import com.fuelytics.backend.entity.User;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;

    private final BrowserSession sessions;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository, BrowserSession sessions) {
        this.sessions = sessions;
        this.jwtService = jwtService;
        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain)
            throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");

        boolean bearer = authHeader != null && authHeader.startsWith("Bearer ");
        String path = request.getRequestURI().substring(request.getContextPath().length());
        boolean login = path.equals("/api/users/login") || path.equals("/api/users/register")
                || path.equals("/api/auth/google/login") || path.equals("/api/auth/google/register")
                || path.equals("/api/auth/google/challenge") && request.getHeader("X-Fuelytics-User") == null;
        boolean logout = path.equals("/api/users/session") && "DELETE".equals(request.getMethod());
        String token = bearer ? authHeader.substring(7) : sessions.read(request);
        if (!bearer && (login || logout)) token = null;
        String expected = request.getHeader("X-Fuelytics-User");
        if (token == null) {
            if (expected != null && !login && !logout) response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            else filterChain.doFilter(request, response);
            return;
        }

        String email;
        if (bearer) {
            var session = jwtService.verifySession(token);
            User user = session == null ? null : userRepository.findByEmail(session.email());
            if (user == null || !session.userId().equals(user.getId())) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            email = session.email();
        } else {
            boolean checking = path.equals("/api/users/session");
            boolean polling = path.equals("/api/notifications") && "GET".equals(request.getMethod());
            var session = sessions.resolve(token, !checking && !polling);
            if (session == null) {
                // An expired cookie must not prevent anonymous visits to public pages.
                if (expected == null) filterChain.doFilter(request, response);
                else response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            if (expected != null && !expected.equals(session.userId().toString())) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            if (checking) {
                request.setAttribute(BrowserSession.ATTRIBUTE,
                        new BrowserSession.Identity(session.userId(), session.username(), session.expiresAt()));
            }
            email = session.email();
        }

        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(
                        email,
                        null,
                        Collections.emptyList()
                );

        SecurityContextHolder.getContext().setAuthentication(auth);

        filterChain.doFilter(request, response);
    }
}
