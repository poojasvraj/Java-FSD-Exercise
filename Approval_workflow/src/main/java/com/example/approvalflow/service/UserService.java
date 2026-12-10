package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateUserDto;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ConflictException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.UserRepository;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final MongoTemplate mongoTemplate;

    public UserService(UserRepository userRepository, PasswordEncoder passwordEncoder, MongoTemplate mongoTemplate) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.mongoTemplate = mongoTemplate;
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

    /**
     * Atomic +1/-1 on users.activeRequestCount (requests that are PENDING or ESCALATED).
     * Bumping version too means a stale User save elsewhere fails instead of overwriting the count.
     * No transaction here (that needs a replica set), so a crash between the request save and this
     * call can leave the counter off by one - it's a display number, not something we decide on.
     */
    public void adjustActiveRequestCount(String userId, int delta) {
        Criteria criteria = Criteria.where("_id").is(userId);
        if (delta < 0) {
            criteria = criteria.and("activeRequestCount").gte(-delta); // never go below zero
        }
        Update update = new Update().inc("activeRequestCount", delta).inc("version", 1)
                .set("updatedAt", Instant.now());
        mongoTemplate.updateFirst(new Query(criteria), update, User.class);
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
