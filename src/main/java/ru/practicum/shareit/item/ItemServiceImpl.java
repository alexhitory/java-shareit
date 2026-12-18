package ru.practicum.shareit.item;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.practicum.shareit.booking.Booking;
import ru.practicum.shareit.booking.BookingRepository;
import ru.practicum.shareit.booking.BookingStatus;
import ru.practicum.shareit.exception.BadRequestException;
import ru.practicum.shareit.exception.ForbiddenException;
import ru.practicum.shareit.exception.NotFoundException;
import ru.practicum.shareit.item.dto.ItemDto;
import ru.practicum.shareit.item.dto.CommentDto;
import ru.practicum.shareit.item.dto.ItemBookingDto;
import ru.practicum.shareit.item.model.Item;
import ru.practicum.shareit.user.User;
import ru.practicum.shareit.user.UserRepository;
import java.util.List;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ItemServiceImpl implements ItemService {
    private final ItemRepository repository;
    private final UserRepository userRepository;
    private final BookingRepository bookingRepository;
    private final CommentRepository commentRepository;

    @Override
    @Transactional
    public ItemDto create(long userId, ItemDto dto) {
        Item item = ItemMapper.toModel(dto, requireUser(userId));
        item.setId(null);
        return ItemMapper.toDto(repository.save(item));
    }

    @Override
    @Transactional
    public ItemDto update(long userId, long itemId, ItemDto dto) {
        requireUser(userId);
        Item item = requireItem(itemId);
        if (item.getOwner().getId() != userId) {
            throw new ForbiddenException("Only the owner can edit this item");
        }
        if (dto.getName() != null) {
            item.setName(dto.getName());
        }
        if (dto.getDescription() != null) {
            item.setDescription(dto.getDescription());
        }
        if (dto.getAvailable() != null) {
            item.setAvailable(dto.getAvailable());
        }
        return ItemMapper.toDto(repository.save(item));
    }

    @Override
    public ItemDto getById(long itemId, Long userId) {
        return toDetails(requireItem(itemId), userId, LocalDateTime.now());
    }

    @Override
    public List<ItemDto> getByOwner(long userId) {
        requireUser(userId);
        LocalDateTime now = LocalDateTime.now();
        return repository.findByOwnerIdOrderByIdAsc(userId).stream()
                .map(item -> toDetails(item, userId, now)).toList();
    }

    @Override
    public List<ItemDto> search(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        return repository.searchAvailable(text).stream().map(ItemMapper::toDto).toList();
    }

    @Override
    @Transactional
    public CommentDto addComment(long userId, long itemId, CommentDto dto) {
        User author = requireUser(userId);
        Item item = requireItem(itemId);
        if (dto.getText() == null || dto.getText().isBlank()) {
            throw new BadRequestException("Comment must not be blank");
        }
        LocalDateTime now = LocalDateTime.now();
        if (!bookingRepository.existsByItemIdAndBookerIdAndStatusAndEndBefore(
                itemId, userId, BookingStatus.APPROVED, now)) {
            throw new BadRequestException("Only users who completed an approved booking can comment");
        }
        return toCommentDto(commentRepository.save(new Comment(null, dto.getText(), item, author, now)));
    }

    private ItemDto toDetails(Item item, Long userId, LocalDateTime now) {
        ItemDto dto = ItemMapper.toDto(item);
        dto.setComments(commentRepository.findByItemIdOrderByCreatedDescIdDesc(item.getId()).stream()
                .map(this::toCommentDto).toList());
        if (item.getOwner().getId().equals(userId)) {
            bookingRepository.findFirstByItemIdAndStatusAndStartLessThanEqualOrderByStartDescIdDesc(
                    item.getId(), BookingStatus.APPROVED, now)
                    .map(this::toItemBookingDto).ifPresent(dto::setLastBooking);
            bookingRepository.findFirstByItemIdAndStatusAndStartAfterOrderByStartAscIdAsc(
                    item.getId(), BookingStatus.APPROVED, now)
                    .map(this::toItemBookingDto).ifPresent(dto::setNextBooking);
        }
        return dto;
    }

    private ItemBookingDto toItemBookingDto(Booking booking) {
        return new ItemBookingDto(booking.getId(), booking.getBooker().getId(), booking.getStart(), booking.getEnd());
    }

    private CommentDto toCommentDto(Comment comment) {
        return new CommentDto(comment.getId(), comment.getText(), comment.getAuthor().getName(), comment.getCreated());
    }

    private User requireUser(long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("User not found: " + userId));
    }

    private Item requireItem(long itemId) {
        return repository.findById(itemId)
                .orElseThrow(() -> new NotFoundException("Item not found: " + itemId));
    }
}
