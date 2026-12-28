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
import jakarta.transaction.Transactional;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.HashSet;

@Service
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UserService {

    UserMapper userMapper;
    UserRepository userRepository;
    PasswordEncoder passwordEncoder;
    RoleRepository roleRepository;

    @Transactional
    public UserResponse createUser(UserCreationRequest request){
        if (userRepository.existsByEmail(request.getEmail()))
            throw new AppException(ErrorCode.USER_NOT_EXISTS);

        User user = userMapper.toUser(request);
        user.setPassword(passwordEncoder.encode(user.getPassword()));

        HashSet<Role> roles = new HashSet<>();
        roleRepository.findById(RoleDefine.USER.name()).ifPresent(roles::add);

        user.setRoles(roles);

        try {
            user =  userRepository.save(user);
        }catch (AppException e){
            throw new AppException(ErrorCode.USER_NOT_EXISTS);
        }

        return userMapper.toUserResponse(userRepository.save(user));
    }

    @Transactional
    public UserResponse internalCreateUser(UserCreationRequest request){
        if (userRepository.existsByEmail(request.getEmail()))
            throw new AppException(ErrorCode.USER_NOT_EXISTS);

        User user = userMapper.toUser(request);
        user.setPassword(passwordEncoder.encode(user.getPassword()));

        HashSet<Role> roles = new HashSet<>();
        roleRepository.findById(RoleDefine.STAFF.name()).ifPresent(roles::add);
        user.setRoles(roles);

        try {
            user =  userRepository.save(user);
        }catch (AppException e){
            throw new AppException(ErrorCode.USER_NOT_EXISTS);
        }

        return userMapper.toUserResponse(userRepository.save(user));
    }

    @PreAuthorize("hasRole('ADMIN')")
    public UserResponse getUserById(String id){
        User user = userRepository.findById(id).orElseThrow(
                () -> new RuntimeException("User with id " + id + " not found")
        );

        return userMapper.toUserResponse(user);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public PageResponse<UserResponse> getAllUsers(int page, int size){

        Sort sort = Sort.by(Sort.Direction.DESC, "id");
        Pageable pageable = PageRequest.of(page, size, sort);
        var pageData = userRepository.findAll(pageable);

        return PageResponse.<UserResponse>builder()
                .currentPage(page)
                .pageSize(pageData.getSize())
                .totalPages(pageData.getTotalPages())
                .totalElements(pageData.getTotalElements())
                .data(pageData.stream()
                        .map(userMapper::toUserResponse)
                        .toList()
                ).build();
    }

    @Transactional
    public UserResponse updateUser(UserUpdateRequest request){
        String userId = SecurityContextHolder.getContext().getAuthentication().getName();

        var user = userRepository.findById(userId).orElseThrow(
                () -> new AppException(ErrorCode.USER_NOT_FOUND)
        );

        String currentPassword = user.getPassword();
        userMapper.updateUser(user, request);
        user.setPassword(request.getPassword() == null || request.getPassword().isBlank()
                ? currentPassword
                : passwordEncoder.encode(request.getPassword()));

        return userMapper.toUserResponse(user);
    }

    @PreAuthorize("hasRole('ADMIN')")
    public void deleteUserById(String id){
        userRepository.deleteById(id);
    }

    public UserResponse getMyInfor() {
        String userId = SecurityContextHolder.getContext().getAuthentication().getName();

        return userMapper.toUserResponse(userRepository.findById(userId).orElseThrow(
                () -> new AppException(ErrorCode.USER_NOT_EXISTS)
        ));
    }
}