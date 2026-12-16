package com.bandage.ecommerce.service;

import com.bandage.ecommerce.dto.response.RoleResponse;
import com.bandage.ecommerce.entity.Role;
import com.bandage.ecommerce.repository.RoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoleService {

    /** Code of the admin role (seeded by DataSeeder). It cannot be chosen at sign-up and is not listed. */
    public static final String ADMIN_ROLE_CODE = "admin";

    private final RoleRepository roleRepository;

    public static boolean isAdmin(Role role) {
        return ADMIN_ROLE_CODE.equalsIgnoreCase(role.getCode());
    }

    /** Roles a user can sign up with: every role except admin. */
    public List<RoleResponse> getSignUpRoles() {
        return roleRepository.findAll().stream()
                .filter(role -> !isAdmin(role))
                .map(RoleResponse::from)
                .collect(Collectors.toList());
    }
}
