package com.api.identity.service;

import com.api.identity.constant.RoleDefine;
import com.api.identity.dto.PageResponse;
import com.api.identity.dto.request.UserCreationRequest;
import com.api.identity.dto.request.UserUpdateRequest;
import com.api.identity.dto.response.UserResponse;
import com.api.identity.entity.Role;
import com.api.identity.entity.User;
import com.api.identity.exception.AppException;
import com.api.identity.exception.ErrorCode;
import com.api.identity.mapper.UserMapper;
import com.api.identity.repository.RoleRepository;
import com.api.identity.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserMapper userMapper;

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private RoleRepository roleRepository;

    @InjectMocks
    private UserService userService;

    private User user;
    private UserResponse userResponse;

    @BeforeEach
    void setUp() {
        user = User.builder()
                .id("user-01")
                .username("testuser")
                .password("encoded-password")
                .email("test@gmail.com")
                .build();

        userResponse = UserResponse.builder()
                .id("user-01")
                .username("testuser")
                .email("test@gmail.com")
                .build();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    // ================= CREATE USER =================

    @Test
    void createUser_Success() {
        UserCreationRequest request = UserCreationRequest.builder()
                .username("testuser")
                .password("123456")
                .email("test@gmail.com")
                .build();

        Role role = Role.builder()
                .name(RoleDefine.USER.name())
                .build();

        when(userRepository.existsByEmail(request.getEmail()))
                .thenReturn(false);

        when(userMapper.toUser(request))
                .thenReturn(user);

        when(passwordEncoder.encode("encoded-password"))
                .thenReturn("encoded-password");

        when(roleRepository.findById(RoleDefine.USER.name()))
                .thenReturn(Optional.of(role));

        when(userRepository.save(any(User.class)))
                .thenReturn(user);

        when(userMapper.toUserResponse(user))
                .thenReturn(userResponse);

        UserResponse result = userService.createUser(request);

        assertNotNull(result);
        assertEquals("user-01", result.getId());
        assertEquals("testuser", result.getUsername());

        assertTrue(user.getRoles().contains(role));

        verify(userRepository).existsByEmail(request.getEmail());
        verify(passwordEncoder).encode(anyString());
        verify(userRepository, times(1)).save(user);
        verify(userMapper).toUserResponse(user);
    }

    @Test
    void createUser_EmailAlreadyExists_ThrowsException() {
        UserCreationRequest request = UserCreationRequest.builder()
                .email("test@gmail.com")
                .build();

        when(userRepository.existsByEmail(request.getEmail()))
                .thenReturn(true);

        AppException exception = assertThrows(
                AppException.class,
                () -> userService.createUser(request)
        );

        assertEquals(
                ErrorCode.USER_NOT_EXISTS,
                exception.getErrorCode()
        );

        verify(userRepository, never()).save(any());
        verify(userMapper, never()).toUser(any());
    }

    @Test
    void createUser_RoleNotFound_CreatesUserWithoutRole() {
        UserCreationRequest request = UserCreationRequest.builder()
                .username("testuser")
                .password("123456")
                .email("test@gmail.com")
                .build();

        when(userRepository.existsByEmail(anyString()))
                .thenReturn(false);

        when(userMapper.toUser(request))
                .thenReturn(user);

        when(passwordEncoder.encode(anyString()))
                .thenReturn("encoded-password");

        when(roleRepository.findById(RoleDefine.USER.name()))
                .thenReturn(Optional.empty());

        when(userRepository.save(any(User.class)))
                .thenReturn(user);

        when(userMapper.toUserResponse(user))
                .thenReturn(userResponse);

        UserResponse result = userService.createUser(request);

        assertNotNull(result);
        assertTrue(user.getRoles().isEmpty());

        verify(userRepository, times(1)).save(user);
    }

    // ================= INTERNAL CREATE USER =================

    @Test
    void internalCreateUser_Success() {
        UserCreationRequest request = UserCreationRequest.builder()
                .username("staff")
                .password("123456")
                .email("staff@gmail.com")
                .build();

        Role staffRole = Role.builder()
                .name(RoleDefine.STAFF.name())
                .build();

        when(userRepository.existsByEmail(anyString()))
                .thenReturn(false);

        when(userMapper.toUser(request))
                .thenReturn(user);

        when(passwordEncoder.encode(anyString()))
                .thenReturn("encoded-password");

        when(roleRepository.findById(RoleDefine.STAFF.name()))
                .thenReturn(Optional.of(staffRole));

        when(userRepository.save(any(User.class)))
                .thenReturn(user);

        when(userMapper.toUserResponse(user))
                .thenReturn(userResponse);

        UserResponse result = userService.internalCreateUser(request);

        assertNotNull(result);
        assertTrue(user.getRoles().contains(staffRole));

        verify(roleRepository).findById(RoleDefine.STAFF.name());
        verify(userRepository, times(1)).save(user);
    }

    // ================= GET USER BY ID =================

    @Test
    void getUserById_Success() {
        when(userRepository.findById("user-01"))
                .thenReturn(Optional.of(user));

        when(userMapper.toUserResponse(user))
                .thenReturn(userResponse);

        UserResponse result = userService.getUserById("user-01");

        assertNotNull(result);
        assertEquals("user-01", result.getId());

        verify(userRepository).findById("user-01");
        verify(userMapper).toUserResponse(user);
    }

    @Test
    void getUserById_UserNotFound_ThrowsException() {
        when(userRepository.findById("unknown"))
                .thenReturn(Optional.empty());

        RuntimeException exception = assertThrows(
                RuntimeException.class,
                () -> userService.getUserById("unknown")
        );

        assertEquals(
                "User with id unknown not found",
                exception.getMessage()
        );

        verify(userMapper, never()).toUserResponse(any());
    }

    // ================= GET ALL USERS =================

    @Test
    void getAllUsers_Success() {
        User secondUser = User.builder()
                .id("user-02")
                .username("seconduser")
                .build();

        UserResponse secondResponse = UserResponse.builder()
                .id("user-02")
                .username("seconduser")
                .build();

        Page<User> pageData = new PageImpl<>(
                List.of(user, secondUser)
        );

        when(userRepository.findAll(any(
                org.springframework.data.domain.Pageable.class
        ))).thenReturn(pageData);

        when(userMapper.toUserResponse(user))
                .thenReturn(userResponse);

        when(userMapper.toUserResponse(secondUser))
                .thenReturn(secondResponse);

        PageResponse<UserResponse> result =
                userService.getAllUsers(0, 10);

        assertNotNull(result);
        assertEquals(0, result.getCurrentPage());
        assertEquals(10, result.getPageSize());
        assertEquals(2, result.getTotalElements());
        assertEquals(1, result.getTotalPages());
        assertEquals(2, result.getData().size());

        verify(userRepository).findAll(any(
                org.springframework.data.domain.Pageable.class
        ));
    }

    // ================= UPDATE USER =================

    @Test
    void updateUser_Success_WithoutChangingPassword() {
        setAuthenticatedUser("user-01");

        UserUpdateRequest request = UserUpdateRequest.builder()
                .username("updated-user")
                .password(null)
                .firstName("Updated")
                .build();

        when(userRepository.findById("user-01"))
                .thenReturn(Optional.of(user));

        when(userMapper.toUserResponse(user))
                .thenReturn(userResponse);

        UserResponse result = userService.updateUser(request);

        assertNotNull(result);
        assertEquals("encoded-password", user.getPassword());

        verify(userMapper).updateUser(user, request);
        verify(passwordEncoder, never()).encode(anyString());
    }

    @Test
    void updateUser_Success_WithNewPassword() {
        setAuthenticatedUser("user-01");

        UserUpdateRequest request = UserUpdateRequest.builder()
                .password("new-password")
                .build();

        when(userRepository.findById("user-01"))
                .thenReturn(Optional.of(user));

        when(passwordEncoder.encode("new-password"))
                .thenReturn("new-encoded-password");

        when(userMapper.toUserResponse(user))
                .thenReturn(userResponse);

        UserResponse result = userService.updateUser(request);

        assertNotNull(result);
        assertEquals("new-encoded-password", user.getPassword());

        verify(passwordEncoder).encode("new-password");
        verify(userMapper).updateUser(user, request);
    }

    @Test
    void updateUser_UserNotFound_ThrowsException() {
        setAuthenticatedUser("unknown");

        UserUpdateRequest request = UserUpdateRequest.builder()
                .username("updated-user")
                .build();

        when(userRepository.findById("unknown"))
                .thenReturn(Optional.empty());

        AppException exception = assertThrows(
                AppException.class,
                () -> userService.updateUser(request)
        );

        assertEquals(
                ErrorCode.USER_NOT_FOUND,
                exception.getErrorCode()
        );

        verify(userMapper, never()).updateUser(any(), any());
    }

    // ================= DELETE USER =================

    @Test
    void deleteUserById_Success() {
        doNothing().when(userRepository).deleteById("user-01");

        userService.deleteUserById("user-01");

        verify(userRepository).deleteById("user-01");
    }

    // ================= GET MY INFORMATION =================

    @Test
    void getMyInfor_Success() {
        setAuthenticatedUser("user-01");

        when(userRepository.findById("user-01"))
                .thenReturn(Optional.of(user));

        when(userMapper.toUserResponse(user))
                .thenReturn(userResponse);

        UserResponse result = userService.getMyInfor();

        assertNotNull(result);
        assertEquals("user-01", result.getId());

        verify(userRepository).findById("user-01");
    }

    @Test
    void getMyInfor_UserNotFound_ThrowsException() {
        setAuthenticatedUser("unknown");

        when(userRepository.findById("unknown"))
                .thenReturn(Optional.empty());

        AppException exception = assertThrows(
                AppException.class,
                () -> userService.getMyInfor()
        );

        assertEquals(
                ErrorCode.USER_NOT_EXISTS,
                exception.getErrorCode()
        );
    }

    private void setAuthenticatedUser(String userId) {
        var authentication =
                new UsernamePasswordAuthenticationToken(
                        userId,
                        null,
                        List.of()
                );

        SecurityContextHolder.getContext()
                .setAuthentication(authentication);
    }
}
