package com.eventiq.backend.event.controller;

import com.eventiq.backend.event.dto.EventTypeResponse;
import com.eventiq.backend.event.mapper.EventMapper;
import com.eventiq.backend.event.service.EventTypeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/event-types")
@RequiredArgsConstructor
@Tag(name = "Event Types", description = "Available event categories referrers can submit leads under")
public class EventTypeController {

    private final EventTypeService eventTypeService;
    private final EventMapper eventMapper;

    @GetMapping
    @Operation(summary = "List active event types")
    public ResponseEntity<List<EventTypeResponse>> listActive() {
        var response = eventTypeService.listActive().stream().map(eventMapper::toResponse).toList();
        return ResponseEntity.ok(response);
    }
}
