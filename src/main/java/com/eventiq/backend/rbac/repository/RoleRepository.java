package com.eventiq.backend.rbac.repository;

import com.eventiq.backend.rbac.entity.Role;
import com.eventiq.backend.rbac.entity.RoleName;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<Role, UUID> {

    Optional<Role> findByName(String name);

    default Optional<Role> findByName(RoleName name) {
        return findByName(name.name());
    }
}
