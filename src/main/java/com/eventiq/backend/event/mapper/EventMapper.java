package com.eventiq.backend.event.mapper;

import com.eventiq.backend.event.dto.EventResponse;
import com.eventiq.backend.event.dto.EventTypeResponse;
import com.eventiq.backend.event.entity.Event;
import com.eventiq.backend.event.entity.EventType;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

/**
 * Deliberately exposes two distinct mapping methods rather than one method
 * with an "isAuthorized" boolean flag: {@link #toResponse} (full detail,
 * host contact included) and {@link #toMaskedResponse} (host contact
 * nulled). Callers must explicitly choose which one applies to their
 * authorization context — see Section 6: masking happens at the DTO/mapper
 * layer, never left to the frontend. A single method with a boolean
 * parameter is easy to accidentally call with the wrong value; two
 * differently-named methods make the choice visible at every call site.
 */
@Mapper(componentModel = "spring")
public interface EventMapper {

    @Mapping(target = "eventTypeName", source = "eventType.name")
    @Mapping(target = "servicesNeeded", source = "servicesNeeded", qualifiedByName = "arrayToSet")
    EventResponse toResponse(Event event);

    @Mapping(target = "eventTypeName", source = "eventType.name")
    @Mapping(target = "servicesNeeded", source = "servicesNeeded", qualifiedByName = "arrayToSet")
    @Mapping(target = "hostPhone", ignore = true)
    @Mapping(target = "hostEmail", ignore = true)
    EventResponse toMaskedResponse(Event event);

    EventTypeResponse toResponse(EventType eventType);

    @Named("arrayToSet")
    default Set<String> arrayToSet(String[] values) {
        if (values == null) {
            return Set.of();
        }
        return Arrays.stream(values).collect(Collectors.toUnmodifiableSet());
    }
}
