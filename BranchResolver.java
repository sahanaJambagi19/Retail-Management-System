package com.retailmanagement.service;

import com.retailmanagement.entity.Branch;
import com.retailmanagement.exception.ApiException;
import com.retailmanagement.repository.BranchRepository;
import com.retailmanagement.security.AuthUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class BranchResolver {
    private final BranchRepository branches;

    /** The user's own branch, or the first active branch for users without one (e.g. SUPER_ADMIN). */
    public Branch resolve(AuthUser u) {
        if (u.branchId() != null) return branches.findById(u.branchId()).orElseThrow(() -> ApiException.notFound("Branch"));
        return branches.findByActiveTrueOrderByIdAsc().stream().findFirst()
                .orElseThrow(() -> ApiException.badRequest("NO_BRANCH", "No active branch is configured"));
    }
}
