package ru.practicum.shareit.item.dto;

import java.time.LocalDateTime;

public record ItemBookingDto(Long id, Long bookerId, LocalDateTime start, LocalDateTime end) {
}
