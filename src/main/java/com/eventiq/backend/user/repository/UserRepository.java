package com.eventiq.backend.user.repository;

import com.eventiq.backend.user.entity.User;
import com.eventiq.backend.user.entity.UserStatus;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByPhone(String phone);

    long countByStatus(UserStatus status);
}
