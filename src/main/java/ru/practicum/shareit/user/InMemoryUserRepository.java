package ru.practicum.shareit.user;

import org.springframework.stereotype.Repository;
import ru.practicum.shareit.exception.ConflictException;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Repository
public class InMemoryUserRepository implements UserRepository {
    private final Map<Long, User> users = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    @Override
    public synchronized User save(User user) {
        boolean duplicate = users.values().stream()
                .anyMatch(existing -> existing.getEmail().equalsIgnoreCase(user.getEmail())
                        && !Objects.equals(existing.getId(), user.getId()));
        if (duplicate) {
            throw new ConflictException("Email is already registered");
        }
        User saved = copy(user);
        if (saved.getId() == null) {
            saved.setId(sequence.incrementAndGet());
        }
        users.put(saved.getId(), saved);
        return copy(saved);
    }

    @Override
    public Optional<User> findById(long id) {
        return Optional.ofNullable(users.get(id)).map(this::copy);
    }

    @Override
    public List<User> findAll() {
        return users.values().stream().sorted(Comparator.comparing(User::getId)).map(this::copy).toList();
    }

    @Override
    public synchronized void deleteById(long id) {
        users.remove(id);
    }

    private User copy(User user) {
        return new User(user.getId(), user.getName(), user.getEmail());
    }
}
