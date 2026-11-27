package com.retailmanagement.service;

import com.retailmanagement.dto.UserDto;
import com.retailmanagement.entity.User;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.RefreshTokenRepository;
import com.retailmanagement.repository.UserRepository;
import com.retailmanagement.security.SecurityUtil;
import com.retailmanagement.util.PasswordPolicy;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class UserService {
    private final UserRepository users;
    private final RefreshTokenRepository refreshTokens;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    private User me() { return users.findById(SecurityUtil.current().id()).orElseThrow(() -> ApiException.notFound("User")); }

    @Transactional(readOnly = true)
    public UserDto.Info profile() { return UserDto.Info.from(me()); }

    @Transactional
    public UserDto.Info updateProfile(UserDto.ProfileRequest r) {
        User u = me();
        if (users.existsByEmailIgnoreCaseAndIdNot(r.email(), u.getId())) throw ApiException.conflict("DUPLICATE_EMAIL", "Email is already in use");
        u.setFullName(r.fullName().trim()); u.setEmail(r.email().trim().toLowerCase());
        u.setPhone(r.phone() == null || r.phone().isBlank() ? null : r.phone().trim());
        audit.log("PROFILE_UPDATED", "User", u.getId(), "Profile updated");
        return UserDto.Info.from(u);
    }

    @Transactional
    public void changePassword(UserDto.ChangePasswordRequest r) {
        User u = me();
        if (!encoder.matches(r.currentPassword(), u.getPasswordHash())) throw ApiException.badRequest("WRONG_PASSWORD", "Current password is incorrect");
        PasswordPolicy.check(r.newPassword());
        if (encoder.matches(r.newPassword(), u.getPasswordHash())) throw ApiException.badRequest("SAME_PASSWORD", "New password must differ from the current one");
        u.setPasswordHash(encoder.encode(r.newPassword()));
        refreshTokens.revokeAllForUser(u.getId());   // forces re-login on every device
        audit.log("PASSWORD_CHANGED", "User", u.getId(), "Password changed");
    }
}
