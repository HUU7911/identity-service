package com.api.chat.dto.response;

import com.api.chat.entity.Role;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;
import java.util.Set;

@Data
@NoArgsConstructor
@AllArgsConstructor
@Builder
@FieldDefaults(level = AccessLevel.PRIVATE)
public class UserResponse {

    String id;

    String username;
    String password;
    String firstName;
    String lastName;
    String email;
    LocalDate birthDate;
    Set<Role> roles;
}
