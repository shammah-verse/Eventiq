package com.eventiq.backend.config.seed;

import com.eventiq.backend.rbac.entity.RoleName;
import com.eventiq.backend.rbac.repository.RoleRepository;
import com.eventiq.backend.user.entity.User;
import com.eventiq.backend.user.entity.UserStatus;
import com.eventiq.backend.user.repository.UserRepository;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Bootstraps a single SUPER_ADMIN account on startup, per Section 9's "seed
 * script (admin user, ...)" requirement. Deliberately NOT a Flyway
 * migration: a bcrypt hash for a fixed default password baked into a SQL
 * file that ships in a public git repo is a textbook default-credential
 * vulnerability — repos get scanned for exactly this pattern within minutes
 * of going public. Instead, this reads credentials from environment
 * variables at boot and is idempotent (does nothing if a SUPER_ADMIN
 * already exists), so it's safe to leave enabled across restarts and
 * environments.
 *
 * Sample event types and commission rules from Section 9 are seeded in
 * Phase 3 once the event/ and commission/ modules exist — seeding rows for
 * tables that don't have corresponding entities/migrations yet isn't
 * meaningful.
 */
@Component
@RequiredArgsConstructor
public class AdminUserSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AdminUserSeeder.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final BCryptPasswordEncoder passwordEncoder;

    @Value("${app.seed.admin-email:}")
    private String adminEmail;

    @Value("${app.seed.admin-password:}")
    private String adminPassword;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean superAdminExists = userRepository.findAll().stream()
                .anyMatch(u -> u.getRoles().stream().anyMatch(r -> r.getName().equals(RoleName.SUPER_ADMIN.name())));
        if (superAdminExists) {
            return;
        }

        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            log.warn("No SUPER_ADMIN account exists and ADMIN_EMAIL/ADMIN_PASSWORD are not set — "
                    + "skipping admin bootstrap. Set both env vars and restart to create one.");
            return;
        }
        if (adminPassword.length() < 12) {
            log.error("ADMIN_PASSWORD is shorter than 12 characters — refusing to seed a weak admin credential.");
            return;
        }

        var superAdminRole = roleRepository.findByName(RoleName.SUPER_ADMIN)
                .orElseThrow(() -> new IllegalStateException("SUPER_ADMIN role missing — check Flyway seed migration"));

        User admin = new User();
        admin.setEmail(adminEmail.toLowerCase());
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setStatus(UserStatus.ACTIVE);
        admin.setRoles(Set.of(superAdminRole));

        userRepository.save(admin);
        log.info("Seeded initial SUPER_ADMIN account for {}", admin.getEmail());
    }
}
