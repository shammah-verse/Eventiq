package com.eventiq.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * Eventiq backend entry point. {@code @EnableJpaAuditing} activates the
 * {@code @CreatedDate}/{@code @LastModifiedDate} listeners on
 * {@link com.eventiq.backend.common.entity.BaseAuditableEntity}.
 */
@SpringBootApplication
@EnableJpaAuditing
public class EventiqApplication {

    public static void main(String[] args) {
        SpringApplication.run(EventiqApplication.class, args);
    }
}
