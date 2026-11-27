package com.retailmanagement.controller;

import com.retailmanagement.dto.UserDto;
import com.retailmanagement.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {
    private final UserService service;

    @GetMapping("/me") public UserDto.Info me() { return service.profile(); }

    @PutMapping("/me") public UserDto.Info update(@Valid @RequestBody UserDto.ProfileRequest r) { return service.updateProfile(r); }

    @PostMapping("/me/change-password")
    public Map<String, String> change(@Valid @RequestBody UserDto.ChangePasswordRequest r) {
        service.changePassword(r);
        return Map.of("message", "Password changed. Please log in again.");
    }
}
