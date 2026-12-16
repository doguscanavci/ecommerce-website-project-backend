package com.bandage.ecommerce.service;

import com.bandage.ecommerce.dto.request.SignUpRequest;
import com.bandage.ecommerce.entity.Role;
import com.bandage.ecommerce.entity.User;
import com.bandage.ecommerce.exception.ApiException;
import com.bandage.ecommerce.repository.RoleRepository;
import com.bandage.ecommerce.repository.UserRepository;
import com.bandage.ecommerce.security.JwtUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final Role CUSTOMER = new Role(1L, "Müşteri", "customer");
    private static final Role ADMIN = new Role(3L, "Admin", "admin");

    @Mock private UserRepository userRepository;
    @Mock private RoleRepository roleRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtil jwtUtil;

    @InjectMocks private AuthService authService;

    private static SignUpRequest signUpRequest(long roleId) {
        SignUpRequest request = new SignUpRequest();
        request.setName("Yeni Kullanıcı");
        request.setEmail("new@example.com");
        request.setPassword("secret-password");
        request.setRole_id(roleId);
        return request;
    }

    @Test
    void signUpWithAdminRoleIsRejectedAndNothingIsSaved() {
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(roleRepository.findById(ADMIN.getId())).thenReturn(Optional.of(ADMIN));

        assertThatThrownBy(() -> authService.signUp(signUpRequest(ADMIN.getId())))
                .isInstanceOf(ApiException.class)
                .hasMessage("Bu rol ile kayıt olunamaz")
                .satisfies(e -> assertThat(((ApiException) e).getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));

        verify(userRepository, never()).save(any());
    }

    @Test
    void signUpWithCustomerRoleSavesTheUser() {
        when(userRepository.existsByEmail("new@example.com")).thenReturn(false);
        when(roleRepository.findById(CUSTOMER.getId())).thenReturn(Optional.of(CUSTOMER));
        when(passwordEncoder.encode("secret-password")).thenReturn("hashed");

        authService.signUp(signUpRequest(CUSTOMER.getId()));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("new@example.com");
        assertThat(saved.getValue().getPassword()).isEqualTo("hashed");
        assertThat(saved.getValue().getRole()).isSameAs(CUSTOMER);
    }
}
