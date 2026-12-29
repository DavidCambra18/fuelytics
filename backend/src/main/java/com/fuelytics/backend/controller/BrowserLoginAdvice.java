package com.fuelytics.backend.controller;

import java.util.Map;
import com.fuelytics.backend.security.BrowserSession;
import com.fuelytics.backend.security.JwtService;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

@RestControllerAdvice(assignableTypes = {UserController.class, GoogleAuthController.class})
public class BrowserLoginAdvice implements ResponseBodyAdvice<Object> {
    private final BrowserSession sessions;
    private final JwtService jwt;

    public BrowserLoginAdvice(BrowserSession sessions, JwtService jwt) {
        this.sessions = sessions;
        this.jwt = jwt;
    }

    @Override
    public boolean supports(MethodParameter method, Class<? extends HttpMessageConverter<?>> converter) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(Object body, MethodParameter method, MediaType type,
            Class<? extends HttpMessageConverter<?>> converter, ServerHttpRequest request, ServerHttpResponse response) {
        if (!(request instanceof ServletServerHttpRequest servlet) || !sessions.accepts(servlet.getServletRequest())) return body;
        if (body instanceof Map<?, ?> data && data.get("token") instanceof String token) {
            var session = jwt.verifySession(token);
            if (session == null) throw new IllegalStateException("No se pudo iniciar la sesión");
            long seconds = Math.max(1, (session.expiresAt() - System.currentTimeMillis() + 999) / 1000);
            response.getHeaders().add(HttpHeaders.SET_COOKIE, sessions.cookie(token, seconds).toString());
            response.getHeaders().setCacheControl("no-store");
            return Map.of("username", data.get("username"));
        }
        if (method.getMethod() != null && method.getMethod().getName().equals("deleteAccount")) {
            response.getHeaders().add(HttpHeaders.SET_COOKIE, sessions.cookie("", 0).toString());
        }
        return body;
    }
}
