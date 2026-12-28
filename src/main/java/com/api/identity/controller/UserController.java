package com.api.identity.controller;

import com.api.identity.dto.ApiResponse;
import com.api.identity.dto.PageResponse;
import com.api.identity.dto.request.UserCreationRequest;
import com.api.identity.dto.request.UserUpdateRequest;
import com.api.identity.dto.response.UserResponse;
import com.api.identity.service.UserService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class UserController {

    UserService userService;

    @PostMapping("/create")
    ApiResponse<UserResponse> createUser(@RequestBody UserCreationRequest request) {
        return ApiResponse.<UserResponse>builder()
                .results(userService.createUser(request))
                .build();
    }

    @GetMapping("/{Id}")
    ApiResponse<UserResponse> getUser(@PathVariable String Id) {
        return ApiResponse.<UserResponse>builder()
                .results(userService.getUserById(Id))
                .build();
    }

    @GetMapping
    ApiResponse<PageResponse<UserResponse>> getAllUsers(
            @RequestParam(value = "page", required = false, defaultValue = "10") int page,
            @RequestParam(value = "size", required = false, defaultValue = "10") int size
    ) {
        return ApiResponse.<PageResponse<UserResponse>>builder()
                .results(userService.getAllUsers(page, size))
                .build();
    }

    @DeleteMapping("/delete/{Id}")
    ApiResponse<Void> deleteUser(@PathVariable String Id) {
        userService.deleteUserById(Id);

        return ApiResponse.<Void>builder()
                .message("User deleted successfully")
                .build();
    }

    @GetMapping("/myInfor")
    ApiResponse<UserResponse> getMyInFor() {
        return ApiResponse.<UserResponse>builder()
                .results(userService.getMyInfor())
                .build();
    }

    @PutMapping("/update")
    ApiResponse<UserResponse> updateUser(@RequestBody UserUpdateRequest request) {
        return ApiResponse.<UserResponse>builder()
                .results(userService.updateUser(request))
                .build();
    }
}
