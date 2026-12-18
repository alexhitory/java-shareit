package ru.practicum.shareit.booking;

import ru.practicum.shareit.booking.dto.BookingResponseDto;

public final class BookingMapper {
    private BookingMapper() {
    }

    public static BookingResponseDto toDto(Booking booking) {
        return new BookingResponseDto(booking.getId(), booking.getStart(), booking.getEnd(), booking.getStatus(),
                new BookingResponseDto.ItemInfo(booking.getItem().getId(), booking.getItem().getName()),
                new BookingResponseDto.BookerInfo(booking.getBooker().getId()));
    }
}
