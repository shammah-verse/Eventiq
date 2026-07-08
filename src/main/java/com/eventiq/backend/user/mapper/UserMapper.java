package com.eventiq.backend.user.mapper;

import com.eventiq.backend.rbac.entity.Role;
import com.eventiq.backend.user.dto.UserResponse;
import com.eventiq.backend.user.entity.User;
import java.util.Set;
import java.util.stream.Collectors;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface UserMapper {

    @Mapping(target = "roles", source = "roles", qualifiedByName = "rolesToNames")
    UserResponse toResponse(User user);

    @org.mapstruct.Named("rolesToNames")
    default Set<String> rolesToNames(Set<Role> roles) {
        if (roles == null) {
            return Set.of();
        }
        return roles.stream().map(Role::getName).collect(Collectors.toUnmodifiableSet());
    }
}
