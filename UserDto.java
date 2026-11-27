package com.retailmanagement.dto;

import com.retailmanagement.entity.User;
import jakarta.validation.constraints.*;

import java.util.Set;

public final class UserDto {
    private UserDto() { }

    public record Info(Long id, String username, String email, String fullName, String phone,
                       Long branchId, String branchName, Set<String> roles, boolean enabled) {
        public static Info from(User u) {
            return new Info(u.getId(), u.getUsername(), u.getEmail(), u.getFullName(), u.getPhone(),
                    u.getBranch() == null ? null : u.getBranch().getId(), u.getBranch() == null ? null : u.getBranch().getName(),
                    u.roleNames(), u.isEnabled());
        }
    }

    public record LoginRequest(@NotBlank String username, @NotBlank String password) { }
    public record ForgotRequest(@NotBlank @Email String email) { }
    public record ResetRequest(@NotBlank String token, @NotBlank String newPassword) { }
    public record ProfileRequest(@NotBlank @Size(max = 120) String fullName,
                                 @NotBlank @Email @Size(max = 150) String email,
                                 @Pattern(regexp = "^$|^[0-9+\\- ]{7,20}$", message = "Invalid phone number") String phone) { }
    public record ChangePasswordRequest(@NotBlank String currentPassword, @NotBlank String newPassword) { }
}
