package ru.practicum.shareit.item;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.practicum.shareit.exception.ForbiddenException;
import ru.practicum.shareit.exception.NotFoundException;
import ru.practicum.shareit.item.dto.ItemDto;
import ru.practicum.shareit.item.model.Item;
import ru.practicum.shareit.user.User;
import ru.practicum.shareit.user.UserRepository;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ItemServiceImpl implements ItemService {
    private final ItemRepository repository;
    private final UserRepository userRepository;

    @Override
    public ItemDto create(long userId, ItemDto dto) {
        Item item = ItemMapper.toModel(dto, requireUser(userId));
        item.setId(null);
        return ItemMapper.toDto(repository.save(item));
    }

    @Override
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
    public ItemDto getById(long itemId) {
        return ItemMapper.toDto(requireItem(itemId));
    }

    @Override
    public List<ItemDto> getByOwner(long userId) {
        requireUser(userId);
        return repository.findByOwnerId(userId).stream().map(ItemMapper::toDto).toList();
    }

    @Override
    public List<ItemDto> search(String text) {
        return repository.searchAvailable(text).stream().map(ItemMapper::toDto).toList();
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
