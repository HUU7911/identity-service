package com.api.chat.mapper;

import com.api.chat.dto.request.RoleRequest;
import com.api.chat.dto.response.RoleResponse;
import com.api.chat.entity.Role;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface RoleMapper {

    @Mapping(target = "permissions", ignore = true)
    Role toRole(RoleRequest roleRequest);

    @Mapping(target = "name")
    RoleResponse toRoleResponse(Role role);
}
