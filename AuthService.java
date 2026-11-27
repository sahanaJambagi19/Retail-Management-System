package com.retailmanagement.service;

import com.retailmanagement.dto.UserDto;
import com.retailmanagement.entity.*;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.*;
import com.retailmanagement.security.JwtService;
import com.retailmanagement.util.HashUtil;
import com.retailmanagement.util.PasswordPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final int MAX_ATTEMPTS = 5;
    private static final int LOCK_MINUTES = 15;

    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordResetTokenRepository resetTokens;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final AuditService audit;
    private final MailService mail;
    // valid BCrypt hash computed once; used to keep login timing similar for unknown users
    private volatile String dummyHash;
    @Value("${app.jwt.refresh-token-days}") private long refreshDays;
    @Value("${app.public-url}") private String publicUrl;

    public record Tokens(String access, String refresh, UserDto.Info user) { }

    /** noRollbackFor: failed-attempt counters must persist even though the request ends in an error. */
    @Transactional(noRollbackFor = ApiException.class)
    public Tokens login(String identifier, String password) {
        String id = identifier.trim();
        User u = users.findByUsernameIgnoreCase(id).or(() -> users.findByEmailIgnoreCase(id)).orElse(null);
        if (u == null) {
            if (dummyHash == null) dummyHash = encoder.encode("not-a-real-password");
            encoder.matches(password, dummyHash);
            audit.logAs(null, id, "LOGIN_FAILED", "User", null, "Unknown account");
            throw ApiException.unauthorized("Invalid username or password");
        }
        if (!u.isEnabled()) throw ApiException.forbidden("ACCOUNT_DISABLED", "This account has been disabled. Contact an administrator.");
        if (u.getLockedUntil() != null && u.getLockedUntil().isAfter(LocalDateTime.now()))
            throw ApiException.forbidden("ACCOUNT_LOCKED", "Too many failed attempts. Try again later.");
        if (!encoder.matches(password, u.getPasswordHash())) {
            u.setFailedLoginAttempts(u.getFailedLoginAttempts() + 1);
            if (u.getFailedLoginAttempts() >= MAX_ATTEMPTS) {
                u.setLockedUntil(LocalDateTime.now().plusMinutes(LOCK_MINUTES));
                u.setFailedLoginAttempts(0);
            }
            audit.logAs(u.getId(), u.getUsername(), "LOGIN_FAILED", "User", u.getId(), "Wrong password");
            throw ApiException.unauthorized("Invalid username or password");
        }
        u.setFailedLoginAttempts(0);
        u.setLockedUntil(null);
        u.setLastLoginAt(LocalDateTime.now());
        audit.logAs(u.getId(), u.getUsername(), "LOGIN", "User", u.getId(), "Login successful");
        return issue(u, UUID.randomUUID().toString());
    }

    private Tokens issue(User u, String family) {
        String raw = HashUtil.randomToken();
        RefreshToken t = new RefreshToken();
        t.setUser(u); t.setFamilyId(family); t.setTokenHash(HashUtil.sha256(raw));
        t.setExpiresAt(LocalDateTime.now().plusDays(refreshDays));
        refreshTokens.save(t);
        return new Tokens(jwt.createAccessToken(u), raw, UserDto.Info.from(u));
    }

    /** Refresh-token rotation: every use revokes the old token. Re-presenting a used token revokes the whole family. */
    @Transactional(noRollbackFor = ApiException.class)
    public Tokens refresh(String raw) {
        if (raw == null || raw.isBlank()) throw ApiException.unauthorized("Session expired");
        RefreshToken t = refreshTokens.findByTokenHash(HashUtil.sha256(raw)).orElseThrow(() -> ApiException.unauthorized("Session expired"));
        if (t.isRevoked()) {
            refreshTokens.revokeFamily(t.getFamilyId());
            audit.logAs(t.getUser().getId(), t.getUser().getUsername(), "REFRESH_TOKEN_REUSE", "User", t.getUser().getId(), "Revoked token family");
            throw ApiException.unauthorized("Session expired");
        }
        User u = t.getUser();
        if (t.getExpiresAt().isBefore(LocalDateTime.now()) || !u.isEnabled()) throw ApiException.unauthorized("Session expired");
        t.setRevoked(true);
        Tokens next = issue(u, t.getFamilyId());
        t.setReplacedByHash(HashUtil.sha256(next.refresh()));
        return next;
    }

    @Transactional
    public void logout(String raw) {
        if (raw == null || raw.isBlank()) return;
        refreshTokens.findByTokenHash(HashUtil.sha256(raw)).ifPresent(t -> {
            refreshTokens.revokeFamily(t.getFamilyId());
            audit.logAs(t.getUser().getId(), t.getUser().getUsername(), "LOGOUT", "User", t.getUser().getId(), "Logout");
        });
    }

    /** Always succeeds from the caller's perspective so accounts cannot be enumerated. */
    @Transactional
    public void forgotPassword(String email) {
        users.findByEmailIgnoreCase(email.trim()).filter(User::isEnabled).ifPresent(u -> {
            String raw = HashUtil.randomToken();
            PasswordResetToken t = new PasswordResetToken();
            t.setUser(u); t.setTokenHash(HashUtil.sha256(raw)); t.setExpiresAt(LocalDateTime.now().plusMinutes(30));
            resetTokens.save(t);
            mail.send(u.getEmail(), "Password reset", "Use this link within 30 minutes to reset your password:\n" + publicUrl + "/login.html?reset=" + raw);
            audit.logAs(u.getId(), u.getUsername(), "PASSWORD_RESET_REQUESTED", "User", u.getId(), null);
        });
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        PasswordPolicy.check(newPassword);
        PasswordResetToken t = resetTokens.findByTokenHash(HashUtil.sha256(token))
                .filter(x -> !x.isUsed() && x.getExpiresAt().isAfter(LocalDateTime.now()))
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "This reset link is invalid or has expired"));
        User u = t.getUser();
        u.setPasswordHash(encoder.encode(newPassword));
        u.setFailedLoginAttempts(0); u.setLockedUntil(null);
        t.setUsed(true);
        refreshTokens.revokeAllForUser(u.getId());
        audit.logAs(u.getId(), u.getUsername(), "PASSWORD_RESET", "User", u.getId(), "Password reset via token");
    }
}
