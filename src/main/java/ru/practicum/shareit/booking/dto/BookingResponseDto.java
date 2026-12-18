package ru.practicum.shareit.booking.dto;

import ru.practicum.shareit.booking.BookingStatus;
import java.time.LocalDateTime;

public record BookingResponseDto(Long id, LocalDateTime start, LocalDateTime end,
                                 BookingStatus status, ItemInfo item, BookerInfo booker) {
    public record ItemInfo(Long id, String name) {
    }

    public record BookerInfo(Long id) {
    }
}
