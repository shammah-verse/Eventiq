package com.eventiq.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Eventiq backend entry point. {@code @EnableJpaAuditing} activates the
 * {@code @CreatedDate}/{@code @LastModifiedDate} listeners on
 * {@link com.eventiq.backend.common.entity.BaseAuditableEntity}.
 * {@code @EnableScheduling} activates the lead-expiry reaper job (Section
 * 5.1) in lead/scheduler/.
 */
@SpringBootApplication
@EnableJpaAuditing
@EnableScheduling
public class EventiqApplication {

    public static void main(String[] args) {
        SpringApplication.run(EventiqApplication.class, args);
    }
}
