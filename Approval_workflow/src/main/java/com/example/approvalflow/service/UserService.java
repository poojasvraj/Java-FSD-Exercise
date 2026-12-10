package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateUserDto;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ConflictException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public List<UserResponseDto> getAll() {
        return userRepository.findAll().stream().map(UserService::toDto).toList();
    }

    public UserResponseDto getById(String id) {
        return toDto(findUser(id));
    }

    public UserResponseDto create(CreateUserDto dto) {
        String email = dto.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmail(email)) {
            throw new ConflictException("A user with this email already exists");
        }
        User user = new User(dto.name().trim(), email, passwordEncoder.encode(dto.password()), dto.role());
        Instant now = Instant.now();
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        return toDto(userRepository.save(user));
    }

    public UserResponseDto setActive(String id, boolean active) {
        User user = findUser(id);
        user.setActive(active);
        user.setUpdatedAt(Instant.now());
        return toDto(userRepository.save(user));
    }

    public User findUser(String id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    // For anything that needs a working account (creating, submitting, reviewing).
    public User findActiveUser(String id) {
        User user = findUser(id);
        if (!user.isActive()) {
            throw new BadRequestException("User " + user.getName() + " is inactive");
        }
        return user;
    }

    public static UserResponseDto toDto(User user) {
        return new UserResponseDto(user.getId(), user.getName(), user.getEmail(),
                user.getRole(), user.isActive(), user.getActiveRequestCount());
    }
}
