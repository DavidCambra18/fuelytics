package com.fuelytics.backend.security;

import java.util.Date;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.JwtParser;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {

    private final SecretKey key;
    private final JwtParser parser;

    private final long expirationTime;

    public JwtService(
            @Value("${app.jwt.secret}") String jwtSecret,
            @Value("${app.jwt.expiration-ms:3600000}") long expirationTime) {
        byte[] secretBytes;

        try {
            secretBytes = Base64.getDecoder().decode(jwtSecret);
        } catch (IllegalArgumentException exception) {
            secretBytes = jwtSecret.getBytes(StandardCharsets.UTF_8);
        }

        this.key = Keys.hmacShaKeyFor(secretBytes);
        this.parser = Jwts.parser().verifyWith(key).build();
        this.expirationTime = expirationTime;
    }

    public String generateToken(String email, Integer userId) {
        if (userId == null || userId < 1) {
            throw new IllegalArgumentException("El token debe estar vinculado a una cuenta existente");
        }
        return Jwts.builder()
                .subject(email)
                .claim("userId", userId)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationTime))
                .signWith(key)
                .compact();
    }

    public record VerifiedSession(String email, Integer userId, long expiresAt) {}

    public VerifiedSession verifySession(String token) {
        try {
            var claims = parser.parseSignedClaims(token).getPayload();
            var id = claims.get("userId", Integer.class);
            if (id == null || claims.getSubject() == null || claims.getExpiration() == null) return null;
            return new VerifiedSession(claims.getSubject(), id, claims.getExpiration().getTime());
        } catch (JwtException | IllegalArgumentException invalid) {
            return null;
        }
    }

    public boolean belongsToUser(String token, Integer userId) {
        var session = verifySession(token);
        return session != null && session.userId().equals(userId);
    }

    public String extractEmail(String token) {
        return parser.parseSignedClaims(token).getPayload().getSubject();
    }

    public boolean isTokenValid(String token) {
        try {
            parser.parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException invalid) {
            return false;
        }
    }
}
