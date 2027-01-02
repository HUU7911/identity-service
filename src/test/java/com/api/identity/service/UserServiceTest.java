package com.api.identity.service;

import com.api.identity.dto.request.*;
import com.api.identity.entity.*;
import com.api.identity.exception.AppException;
import com.api.identity.mapper.UserMapper;
import com.api.identity.repository.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.*;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock UserRepository userRepository;
    @Mock PasswordEncoder passwordEncoder;
    @Mock RoleRepository roleRepository;
    UserService service;

    @BeforeEach
    void setUp() {
        service = new UserService(
                Mappers.getMapper(UserMapper.class),
                userRepository, passwordEncoder, roleRepository);
    }

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private UserCreationRequest request() {
        return UserCreationRequest.builder()
                .username("john").password("secret123").email("john@test.com").build();
    }

    private User existingUser() {
        User user = User.builder().id("u1").username("john").password("old-hash")
                .firstName("John").email("john@test.com").build();
        SecurityContextHolder.getContext().setAuthentication(new TestingAuthenticationToken("u1", null));
        when(userRepository.findById("u1")).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void createUserEncodesPasswordAndAssignsUserRole() {
        when(passwordEncoder.encode("secret123")).thenReturn("hash");
        when(roleRepository.findById("USER")).thenReturn(Optional.of(Role.builder().name("USER").build()));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        var result = service.createUser(request());

        assertThat(result.getRoles()).extracting(Role::getName).containsExactly("USER");
        verify(userRepository, atLeastOnce()).save(argThat(u -> "hash".equals(u.getPassword())));
    }

    @Test
    void internalCreateUserAssignsStaffRole() {
        when(roleRepository.findById("STAFF")).thenReturn(Optional.of(Role.builder().name("STAFF").build()));
        when(userRepository.save(any(User.class))).thenAnswer(i -> i.getArgument(0));

        assertThat(service.internalCreateUser(request()).getRoles())
                .extracting(Role::getName).containsExactly("STAFF");
    }

    @Test
    void createRejectsDuplicateEmail() {
        when(userRepository.existsByEmail("john@test.com")).thenReturn(true);

        assertThatThrownBy(() -> service.createUser(request())).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> service.internalCreateUser(request())).isInstanceOf(AppException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void getUserByIdThrowsWhenMissing() {
        when(userRepository.findById("x")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getUserById("x")).hasMessageContaining("not found");
    }

    @Test
    void getAllUsersMapsPage() {
        var user = User.builder().id("u1").username("john").build();
        when(userRepository.findAll(any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(user), PageRequest.of(0, 5), 1));

        var page = service.getAllUsers(0, 5);

        assertThat(page.getPageSize()).isEqualTo(5);
        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getData()).hasSize(1);
    }

    @Test
    void updateKeepsPasswordWhenBlank() {
        User user = existingUser();

        service.updateUser(UserUpdateRequest.builder().username("john").password(" ").build());

        assertThat(user.getPassword()).isEqualTo("old-hash");
    }

    @Test
    void updateEncodesNewPassword() {
        User user = existingUser();
        when(passwordEncoder.encode("new-secret")).thenReturn("new-hash");

        service.updateUser(UserUpdateRequest.builder().username("john").password("new-secret").build());

        assertThat(user.getPassword()).isEqualTo("new-hash");
    }

    // LỖI HIỆN TẠI: field không gửi lên bị ghi đè thành null
    @Test
    void partialUpdateCurrentlyErasesOtherFields() {
        User user = existingUser();

        service.updateUser(UserUpdateRequest.builder().username("john").build());

        assertThat(user.getFirstName()).isNull();
        assertThat(user.getEmail()).isNull();
    }

    @Test
    void getMyInforUsesAuthenticatedUser() {
        existingUser();

        assertThat(service.getMyInfor().getUsername()).isEqualTo("john");
    }

    @Test
    void deleteDelegatesToRepository() {
        service.deleteUserById("u1");

        verify(userRepository).deleteById("u1");
    }
}