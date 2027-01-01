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
    private final BrowserSessionStore store = mock(BrowserSessionStore.class);
    private final BrowserSession sessions = new BrowserSession("https://app.example", store);
    private final JwtService jwt = new JwtService("clave-de-pruebas-segura-con-mas-de-32-caracteres", 60_000);

    @AfterEach void clear() { SecurityContextHolder.clearContext(); }

    @Test void checksEmailInRequestBodyWithoutCachingTheResult() throws Exception {
        var service = mock(UserService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new UserController(service, sessions)).build();
        when(service.emailExists("owner@example.com")).thenReturn(false, true);
        for (int status : new int[]{200, 409}) {
            var response = mvc.perform(post("/api/users/check-email").contentType(MediaType.APPLICATION_JSON)
                    .content("{\"email\":\" owner@example.com \"}")).andReturn().getResponse();
            assertEquals(status, response.getStatus());
            assertEquals("no-store", response.getHeader("Cache-Control"));
            assertEquals("", response.getContentAsString());
        }
        assertEquals(400, mvc.perform(post("/api/users/check-email").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"invalid\"}")).andReturn().getResponse().getStatus());
        verify(service, times(2)).emailExists("owner@example.com");
        verifyNoMoreInteractions(service);
    }

    @Test void loginStoresOnlyHttpOnlyCredentialsAndCanBeRestoredAndClosed() throws Exception {
        var user = new User();
        user.setId(7);
        user.setUsername("alice");
        user.setEmail("owner@example.com");
        var users = mock(UserRepository.class);
        when(users.findByEmail(user.getEmail())).thenReturn(user);
        var service = mock(UserService.class);
        String token = jwt.generateToken(user.getEmail(), user.getId());
        String browserToken = "browser-session-test";
        long deadline = System.currentTimeMillis() + 14L * 86_400_000;
        when(store.issue(7, null)).thenReturn(browserToken);
        when(store.cookieSeconds()).thenReturn(30L * 86_400);
        when(store.find(eq(browserToken), anyBoolean())).thenReturn(
                new BrowserSessionStore.Session(7, user.getUsername(), user.getEmail(), deadline));
        when(service.login(any())).thenReturn(Map.of("token", token, "username", user.getUsername()));
        var mvc = MockMvcBuilders.standaloneSetup(new UserController(service, sessions))
                .setControllerAdvice(new BrowserLoginAdvice(sessions, jwt))
                .addFilters(new JwtAuthenticationFilter(jwt, users, sessions)).build();
        var login = mvc.perform(post("/api/users/login").header("X-Fuelytics", "web")
                .header("X-Fuelytics-Remember", "true")
                .header("Origin", "https://app.example").contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\":\"owner@example.com\",\"password\":\"Password1\"}"))
                .andReturn().getResponse();
        assertEquals(200, login.getStatus());
        assertFalse(login.getContentAsString().contains("token"));
        String cookie = login.getHeader("Set-Cookie");
        assertNotNull(cookie);
        assertFalse(cookie.contains(token));
        for (String part : new String[]{"__Host-fuelytics=" + browserToken, "Max-Age=2592000", "Secure", "HttpOnly", "SameSite=None", "Partitioned"})
            assertTrue(cookie.contains(part), part);
        var clientCookie = new Cookie("__Host-fuelytics", browserToken);
        var restore = mvc.perform(get("/api/users/session").header("X-Fuelytics", "web")
                .cookie(clientCookie)).andReturn().getResponse();
        assertTrue(restore.getContentAsString().contains("alice"));
        assertTrue(restore.getContentAsString().contains(Long.toString(deadline)));
        assertFalse(restore.getContentAsString().contains(browserToken));
        verify(store).find(browserToken, false);
        assertEquals(401, mvc.perform(get("/api/users/profile").header("X-Fuelytics", "web")
                .header("X-Fuelytics-User", "8").cookie(clientCookie)).andReturn().getResponse().getStatus());
        assertEquals(403, mvc.perform(delete("/api/users/session")).andReturn().getResponse().getStatus());
        verify(store, never()).revoke(any());
        var logout = mvc.perform(delete("/api/users/session").header("X-Fuelytics", "web").cookie(clientCookie)).andReturn().getResponse();
        assertTrue(logout.getHeader("Set-Cookie").contains("Max-Age=0"));
        verify(store).revoke(browserToken);
    }

    @Test void browserCookieIsTemporaryUnlessExplicitlyRequested() {
        var req = new org.springframework.mock.web.MockHttpServletRequest();
        req.addHeader("X-Fuelytics", "web");
        when(store.issue(7, null)).thenReturn("session-id");
        var cookie = sessions.login(req, 7).toString();
        assertTrue(cookie.contains("HttpOnly"));
        assertFalse(cookie.contains("Max-Age"));
        assertFalse(cookie.contains("Expires"));
        req.addHeader("X-Fuelytics-Remember", "false");
        assertTrue(sessions.login(req, 7).getMaxAge().isNegative());
        verify(store, never()).cookieSeconds();
    }

    @Test void cookieRequiresClientHeaderAndPermittedOrigin() {
        var req = new org.springframework.mock.web.MockHttpServletRequest();
        req.setCookies(new Cookie("__Host-fuelytics", "example"));
        assertNull(sessions.read(req));
        req.addHeader("X-Fuelytics", "web");
        req.addHeader("Origin", "https://other.example");
        assertNull(sessions.read(req));
        assertFalse(new BrowserSession("http://localhost:5173", store).cookie("example", 60).isSecure());
    }
}
