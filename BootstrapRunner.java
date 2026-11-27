package com.retailmanagement.service;

import com.retailmanagement.entity.*;
import com.retailmanagement.enums.RoleName;
import com.retailmanagement.repository.*;
import com.retailmanagement.util.PasswordPolicy;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Creates the first SUPER_ADMIN from environment variables when the users table is empty. No default password exists. */
@Component
@RequiredArgsConstructor
@Slf4j
public class BootstrapRunner implements ApplicationRunner {
    private final UserRepository users;
    private final RoleRepository roles;
    private final BranchRepository branches;
    private final PasswordEncoder encoder;
    @Value("${app.bootstrap.admin-username}") private String username;
    @Value("${app.bootstrap.admin-email:}") private String email;
    @Value("${app.bootstrap.admin-password:}") private String password;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (RoleName r : RoleName.values())
            if (roles.findByName(r.name()).isEmpty()) { Role role = new Role(); role.setName(r.name()); roles.save(role); }
        if (users.count() > 0) return;
        if (email.isBlank() || password.isBlank()) {
            log.error("No users exist. Set BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_PASSWORD and restart to create the first SUPER_ADMIN.");
            return;
        }
        PasswordPolicy.check(password);
        User u = new User();
        u.setUsername(username); u.setEmail(email.toLowerCase()); u.setFullName("Super Administrator");
        u.setPasswordHash(encoder.encode(password));
        u.setBranch(branches.findByActiveTrueOrderByIdAsc().stream().findFirst().orElse(null));
        u.getRoles().add(roles.findByName("SUPER_ADMIN").orElseThrow());
        users.save(u);
        log.info("Initial SUPER_ADMIN '{}' created.", username);
    }
}
