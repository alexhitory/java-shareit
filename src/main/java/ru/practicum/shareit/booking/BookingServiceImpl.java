package ru.practicum.shareit.booking;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.shareit.booking.dto.BookingDto;
import ru.practicum.shareit.booking.dto.BookingResponseDto;
import ru.practicum.shareit.exception.BadRequestException;
import ru.practicum.shareit.exception.ForbiddenException;
import ru.practicum.shareit.exception.NotFoundException;
import ru.practicum.shareit.item.ItemRepository;
import ru.practicum.shareit.item.model.Item;
import ru.practicum.shareit.user.User;
import ru.practicum.shareit.user.UserRepository;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class BookingServiceImpl implements BookingService {
    private final BookingRepository repository;
    private final ItemRepository itemRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional
    public BookingResponseDto create(long userId, BookingDto dto) {
        User booker = requireUser(userId);
        if (dto.getStart() == null || dto.getEnd() == null || !dto.getStart().isAfter(LocalDateTime.now())
                || !dto.getEnd().isAfter(dto.getStart())) {
            throw new BadRequestException("Booking must start in the future and end after its start");
        }
        if (dto.getItemId() == null) {
            throw new BadRequestException("Item id is required");
        }
        Item item = itemRepository.findById(dto.getItemId())
                .orElseThrow(() -> new NotFoundException("Item not found"));
        if (item.getOwner().getId() == userId) {
            throw new NotFoundException("Owner cannot book their own item");
        }
        if (!Boolean.TRUE.equals(item.getAvailable())) {
            throw new BadRequestException("Item is unavailable");
        }
        return BookingMapper.toDto(repository.save(new Booking(null, dto.getStart(), dto.getEnd(),
                item, booker, BookingStatus.WAITING)));
    }

    @Override
    @Transactional
    public BookingResponseDto approve(long userId, long bookingId, boolean approved) {
        requireUser(userId);
        Booking booking = repository.findForUpdate(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking not found"));
        if (booking.getItem().getOwner().getId() != userId) {
            throw new ForbiddenException("Only the owner can approve a booking");
        }
        if (booking.getStatus() != BookingStatus.WAITING) {
            throw new BadRequestException("Only a waiting booking can be approved or rejected");
        }
        booking.setStatus(approved ? BookingStatus.APPROVED : BookingStatus.REJECTED);
        return BookingMapper.toDto(repository.save(booking));
    }

    @Override
    public BookingResponseDto getById(long userId, long bookingId) {
        requireUser(userId);
        Booking booking = repository.findById(bookingId)
                .orElseThrow(() -> new NotFoundException("Booking not found"));
        if (booking.getBooker().getId() != userId && booking.getItem().getOwner().getId() != userId) {
            throw new NotFoundException("Booking is not accessible to this user");
        }
        return BookingMapper.toDto(booking);
    }

    @Override
    public List<BookingResponseDto> getAll(long userId, BookingState state, boolean owner) {
        requireUser(userId);
        LocalDateTime now = LocalDateTime.now();
        Specification<Booking> specification = (root, query, cb) -> {
            var user = owner ? root.get("item").get("owner").get("id") : root.get("booker").get("id");
            var filter = switch (state) {
                case ALL -> cb.conjunction();
                case CURRENT -> cb.and(cb.lessThanOrEqualTo(root.get("start"), now),
                        cb.greaterThanOrEqualTo(root.get("end"), now));
                case PAST -> cb.lessThan(root.get("end"), now);
                case FUTURE -> cb.greaterThan(root.get("start"), now);
                case WAITING -> cb.equal(root.get("status"), BookingStatus.WAITING);
                case REJECTED -> cb.equal(root.get("status"), BookingStatus.REJECTED);
            };
            return cb.and(cb.equal(user, userId), filter);
        };
        return repository.findAll(specification, Sort.by(Sort.Direction.DESC, "start", "id"))
                .stream().map(BookingMapper::toDto).toList();
    }

    private User requireUser(long id) {
        return userRepository.findById(id).orElseThrow(() -> new NotFoundException("User not found: " + id));
    }
}
