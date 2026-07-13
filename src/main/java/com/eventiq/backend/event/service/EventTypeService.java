package com.eventiq.backend.event.service;

import com.eventiq.backend.event.entity.EventType;
import com.eventiq.backend.event.repository.EventTypeRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class EventTypeService {

    private final EventTypeRepository eventTypeRepository;

    @Transactional(readOnly = true)
    public List<EventType> listActive() {
        return eventTypeRepository.findByActiveTrueOrderByNameAsc();
    }
}
