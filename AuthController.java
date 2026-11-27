package com.retailmanagement.controller;

import com.retailmanagement.dto.UserDto;
import com.retailmanagement.security.JwtAuthFilter;
import com.retailmanagement.security.JwtService;
import com.retailmanagement.service.AuthService;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {
    private static final String REFRESH_COOKIE = "refresh_token";
    private final AuthService auth;
    private final JwtService jwt;
    @Value("${app.jwt.cookie-secure}") private boolean secure;
    @Value("${app.jwt.refresh-token-days}") private long refreshDays;
    @Value("${app.jwt.expose-access-token}") private boolean expose;

    private ResponseCookie cookie(String name, String value, String path, Duration age) {
        return ResponseCookie.from(name, value).httpOnly(true).secure(secure).sameSite("Lax").path(path).maxAge(age).build();
    }

    private ResponseEntity<Map<String, Object>> withCookies(AuthService.Tokens t) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("user", t.user());
        if (expose) body.put("accessToken", t.access());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(JwtAuthFilter.ACCESS_COOKIE, t.access(), "/", Duration.ofSeconds(jwt.accessSeconds())).toString())
                .header(HttpHeaders.SET_COOKIE, cookie(REFRESH_COOKIE, t.refresh(), "/api/auth", Duration.ofDays(refreshDays)).toString())
                .body(body);
    }

    private String refreshCookie(HttpServletRequest req) {
        if (req.getCookies() == null) return null;
        for (Cookie c : req.getCookies()) if (REFRESH_COOKIE.equals(c.getName())) return c.getValue();
        return null;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@Valid @RequestBody UserDto.LoginRequest r) {
        return withCookies(auth.login(r.username(), r.password()));
    }

    @PostMapping("/refresh")
    public ResponseEntity<Map<String, Object>> refresh(HttpServletRequest req) {
        return withCookies(auth.refresh(refreshCookie(req)));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(HttpServletRequest req) {
        auth.logout(refreshCookie(req));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(JwtAuthFilter.ACCESS_COOKIE, "", "/", Duration.ZERO).toString())
                .header(HttpHeaders.SET_COOKIE, cookie(REFRESH_COOKIE, "", "/api/auth", Duration.ZERO).toString())
                .body(Map.of("message", "Logged out"));
    }

    @PostMapping("/forgot-password")
    public Map<String, String> forgot(@Valid @RequestBody UserDto.ForgotRequest r) {
        auth.forgotPassword(r.email());
        return Map.of("message", "If that email is registered, a reset link has been sent.");
    }

    @PostMapping("/reset-password")
    public Map<String, String> reset(@Valid @RequestBody UserDto.ResetRequest r) {
        auth.resetPassword(r.token(), r.newPassword());
        return Map.of("message", "Password updated. You can now log in.");
    }
}
