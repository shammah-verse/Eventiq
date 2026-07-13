package com.eventiq.backend.event.repository;

import com.eventiq.backend.event.entity.EventType;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EventTypeRepository extends JpaRepository<EventType, UUID> {

    List<EventType> findByActiveTrueOrderByNameAsc();
}
