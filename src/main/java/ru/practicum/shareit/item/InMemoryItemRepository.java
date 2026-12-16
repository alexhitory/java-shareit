package ru.practicum.shareit.item;

import org.springframework.stereotype.Repository;
import ru.practicum.shareit.item.model.Item;
import ru.practicum.shareit.user.User;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Repository
public class InMemoryItemRepository implements ItemRepository {
    private final Map<Long, Item> items = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    @Override
    public Item save(Item item) {
        Item saved = copy(item);
        if (saved.getId() == null) {
            saved.setId(sequence.incrementAndGet());
        }
        items.put(saved.getId(), saved);
        return copy(saved);
    }

    @Override
    public Optional<Item> findById(long id) {
        return Optional.ofNullable(items.get(id)).map(this::copy);
    }

    @Override
    public List<Item> findByOwnerId(long ownerId) {
        return items.values().stream()
                .filter(item -> item.getOwner().getId() == ownerId)
                .sorted(Comparator.comparing(Item::getId)).map(this::copy).toList();
    }

    @Override
    public List<Item> searchAvailable(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        String query = text.toLowerCase(Locale.ROOT);
        return items.values().stream()
                .filter(item -> Boolean.TRUE.equals(item.getAvailable()))
                .filter(item -> item.getName().toLowerCase(Locale.ROOT).contains(query)
                        || item.getDescription().toLowerCase(Locale.ROOT).contains(query))
                .sorted(Comparator.comparing(Item::getId)).map(this::copy).toList();
    }

    private Item copy(Item item) {
        User owner = item.getOwner();
        return new Item(item.getId(), item.getName(), item.getDescription(), item.getAvailable(),
                new User(owner.getId(), owner.getName(), owner.getEmail()));
    }
}
