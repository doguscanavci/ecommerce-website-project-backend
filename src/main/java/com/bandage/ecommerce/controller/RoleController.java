package com.bandage.ecommerce.controller;

import com.bandage.ecommerce.dto.response.RoleResponse;
import com.bandage.ecommerce.service.RoleService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class RoleController {

    private final RoleService roleService;

    @GetMapping("/roles")
    public List<RoleResponse> getRoles() {
        return roleService.getSignUpRoles();
    }
}
