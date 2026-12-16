package com.bandage.ecommerce.service;

import com.bandage.ecommerce.dto.response.RoleResponse;
import com.bandage.ecommerce.entity.Role;
import com.bandage.ecommerce.repository.RoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoleServiceTest {

    @Mock private RoleRepository roleRepository;

    @InjectMocks private RoleService roleService;

    @Test
    void signUpRolesListEveryRoleExceptAdmin() {
        when(roleRepository.findAll()).thenReturn(List.of(
                new Role(1L, "Müşteri", "customer"),
                new Role(2L, "Mağaza", "store"),
                new Role(3L, "Admin", "admin")));

        List<RoleResponse> roles = roleService.getSignUpRoles();

        assertThat(roles).extracting(RoleResponse::getCode).containsExactly("customer", "store");
    }
}
