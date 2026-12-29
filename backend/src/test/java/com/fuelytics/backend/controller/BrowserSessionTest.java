package com.fuelytics.backend.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

import java.util.Map;
import com.fuelytics.backend.entity.User;
import com.fuelytics.backend.repository.UserRepository;
import com.fuelytics.backend.security.*;
import com.fuelytics.backend.service.UserService;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class BrowserSessionTest {
    private final BrowserSession sessions = new BrowserSession("https://app.example");
    private final JwtService jwt = new JwtService("clave-de-pruebas-segura-con-mas-de-32-caracteres", 60_000);

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void loginStoresOnlyHttpOnlyCredentialsAndCanBeRestoredAndClosed() throws Exception {
        var user = new User();
        user.setId(7);
        user.setUsername("alice");
        user.setEmail("owner@example.com");
        var users = mock(UserRepository.class);
        when(users.findByEmail(user.getEmail())).thenReturn(user);
        var service = mock(UserService.class);
        String token = jwt.generateToken(user.getEmail(), user.getId());
        when(service.login(any())).thenReturn(Map.of("token", token, "username", user.getUsername()));
        var mvc = MockMvcBuilders.standaloneSetup(new UserController(service, sessions))
                .setControllerAdvice(new BrowserLoginAdvice(sessions, jwt))
                .addFilters(new JwtAuthenticationFilter(jwt, users, sessions)).build();
        var login = mvc.perform(post("/api/users/login").header("X-Fuelytics", "web")
                .header("Origin", "https://app.example").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"owner@example.com\",\"password\":\"Password1\"}"))
                .andReturn().getResponse();
        assertEquals(200, login.getStatus());
        assertFalse(login.getContentAsString().contains("token"));
        String cookie = login.getHeader("Set-Cookie");
        assertNotNull(cookie);
        for (String part : new String[]{"__Host-fuelytics=" + token, "Secure", "HttpOnly", "SameSite=None", "Partitioned"})
            assertTrue(cookie.contains(part), part);
        var restore = mvc.perform(get("/api/users/session").header("X-Fuelytics", "web")
                .cookie(new Cookie("__Host-fuelytics", token))).andReturn().getResponse();
        assertTrue(restore.getContentAsString().contains("alice"));
        assertFalse(restore.getContentAsString().contains(token));
        assertEquals(403, mvc.perform(delete("/api/users/session")).andReturn().getResponse().getStatus());
        var logout = mvc.perform(delete("/api/users/session").header("X-Fuelytics", "web")).andReturn().getResponse();
        assertTrue(logout.getHeader("Set-Cookie").contains("Max-Age=0"));
    }

    @Test void cookieRequiresClientHeaderAndPermittedOrigin() {
        var req = new org.springframework.mock.web.MockHttpServletRequest();
        req.setCookies(new Cookie("__Host-fuelytics", "example"));
        assertNull(sessions.read(req));
        req.addHeader("X-Fuelytics", "web");
        req.addHeader("Origin", "https://other.example");
        assertNull(sessions.read(req));
        assertFalse(new BrowserSession("http://localhost:5173").cookie("example", 60).isSecure());
    }
}
