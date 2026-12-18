package ru.practicum.shareit.item;

import ru.practicum.shareit.item.dto.ItemDto;
import ru.practicum.shareit.item.dto.CommentDto;
import java.util.List;

public interface ItemService {
    ItemDto create(long userId, ItemDto dto);

    ItemDto update(long userId, long itemId, ItemDto dto);

    ItemDto getById(long itemId, Long userId);

    CommentDto addComment(long userId, long itemId, CommentDto dto);

    List<ItemDto> getByOwner(long userId);

    List<ItemDto> search(String text);
}
