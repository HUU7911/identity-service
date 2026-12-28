package com.api.identity.mapper;

import com.api.identity.dto.request.PermissionRequest;
import com.api.identity.dto.response.PermissionResponse;
import com.api.identity.entity.Permission;
import org.mapstruct.Mapper;

@Mapper(componentModel = "spring")
public interface PermissionMapper {
    Permission toPermission(PermissionRequest permissionRequest);
    PermissionResponse toPermissionResponse(Permission permission);
}
