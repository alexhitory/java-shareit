package ru.practicum.shareit.user;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Sort;
import ru.practicum.shareit.exception.ConflictException;
import ru.practicum.shareit.exception.NotFoundException;
import ru.practicum.shareit.user.dto.UserDto;
import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserServiceImpl implements UserService {
    private final UserRepository repository;

    @Override
    @Transactional
    public UserDto create(UserDto dto) {
        checkEmail(dto.getEmail(), 0);
        User user = UserMapper.toModel(dto);
        user.setId(null);
        return UserMapper.toDto(repository.save(user));
    }

    @Override
    @Transactional
    public UserDto update(long id, UserDto dto) {
        User user = requireUser(id);
        if (dto.getEmail() != null) {
            checkEmail(dto.getEmail(), id);
        }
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
        return repository.findAll(Sort.by("id")).stream().map(UserMapper::toDto).toList();
    }

    @Override
    @Transactional
    public void delete(long id) {
        requireUser(id);
        repository.deleteById(id);
    }

    private User requireUser(long id) {
        return repository.findById(id).orElseThrow(() -> new NotFoundException("User not found: " + id));
    }

    private void checkEmail(String email, long id) {
        if (repository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ConflictException("Email is already registered");
        }
    }
}
