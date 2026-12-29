package com.fuelytics.backend.security;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class BrowserSession {
    public static final String ATTRIBUTE = BrowserSession.class.getName();
    private final boolean secure;
    private final String origin;
    private final String name;
    private final BrowserSessionStore store;

    public BrowserSession(@Value("${app.cors.allowed-origin}") String frontend, BrowserSessionStore store) {
        this.store = store;
        origin = frontend.replaceAll("/+$", "");
        secure = !origin.matches("http://(localhost|127[.]0[.]0[.]1)(:[0-9]+)?");
        name = secure ? "__Host-fuelytics" : "fuelytics-local";
    }

    // The custom header requires CORS preflight from other origins, including sibling sites.
    public boolean accepts(HttpServletRequest request) {
        String source = request.getHeader("Origin");
        return "web".equals(request.getHeader("X-Fuelytics")) && (source == null || origin.equals(source));
    }

    public String read(HttpServletRequest request) {
        if (!accepts(request) || request.getCookies() == null) return null;
        return Arrays.stream(request.getCookies()).filter(c -> name.equals(c.getName()))
                .map(jakarta.servlet.http.Cookie::getValue).findFirst().orElse(null);
    }

    public ResponseCookie login(HttpServletRequest request, Integer userId) {
        boolean remember = "true".equals(request.getHeader("X-Fuelytics-Remember"));
        return cookie(store.issue(userId, read(request)), remember ? store.cookieSeconds() : -1);
    }

    public BrowserSessionStore.Session resolve(String token, boolean recordActivity) {
        return store.find(token, recordActivity);
    }

    public ResponseCookie logout(HttpServletRequest request) {
        store.revoke(read(request));
        return cookie("", 0);
    }

    public ResponseCookie cookie(String token, long seconds) {
        return ResponseCookie.from(name, token).path("/").httpOnly(true).secure(secure)
                .partitioned(secure).sameSite(secure ? "None" : "Lax").maxAge(seconds).build();
    }

    public record Identity(Integer userId, String username, long expiresAt) {}
}
