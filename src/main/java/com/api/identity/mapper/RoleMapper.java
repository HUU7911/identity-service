package com.api.identity.mapper;

import com.api.identity.dto.request.RoleRequest;
import com.api.identity.dto.response.RoleResponse;
import com.api.identity.entity.Role;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface RoleMapper {

    @Mapping(target = "permissions", ignore = true)
    Role toRole(RoleRequest roleRequest);

    @Mapping(target = "name")
    RoleResponse toRoleResponse(Role role);
}
