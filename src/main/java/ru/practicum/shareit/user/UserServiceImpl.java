package ru.practicum.shareit.user;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.practicum.shareit.exception.NotFoundException;
import ru.practicum.shareit.user.dto.UserDto;
import java.util.List;

@Service
@RequiredArgsConstructor
public class UserServiceImpl implements UserService {
    private final UserRepository repository;

    @Override
    public UserDto create(UserDto dto) {
        User user = UserMapper.toModel(dto);
        user.setId(null);
        return UserMapper.toDto(repository.save(user));
    }

    @Override
    public UserDto update(long id, UserDto dto) {
        User user = requireUser(id);
        if (dto.getName() != null) {
            user.setName(dto.getName());
        }
        if (dto.getEmail() != null) {
            user.setEmail(dto.getEmail());
        }
        return UserMapper.toDto(repository.save(user));
    }

    @Override
    public UserDto getById(long id) {
        return UserMapper.toDto(requireUser(id));
    }

    @Override
    public List<UserDto> getAll() {
        return repository.findAll().stream().map(UserMapper::toDto).toList();
    }

    @Override
    public void delete(long id) {
        requireUser(id);
        repository.deleteById(id);
    }

    private User requireUser(long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("User not found: " + id));
    }
}
