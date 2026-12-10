package com.training.user_registration.service;

import com.training.user_registration.dto.RegisterRequest;
import com.training.user_registration.dto.UpdateUserRequest;
import com.training.user_registration.dto.UserResponse;
import com.training.user_registration.exception.DuplicateEmailException;
import com.training.user_registration.exception.ResourceNotFoundException;
import com.training.user_registration.model.User;
import com.training.user_registration.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserServiceTest {

    private UserRepository repository;
    private PasswordEncoder encoder;
    private UserService service;

    @BeforeEach
    void setUp() {
        repository = mock(UserRepository.class);
        encoder = new BCryptPasswordEncoder();
        service = new UserService(repository, encoder);
        when(repository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            if (u.getId() == null) u.setId("u1");
            return u;
        });
    }

    private RegisterRequest registerRequest() {
        RegisterRequest r = new RegisterRequest();
        r.setFirstName("  Asha ");
        r.setLastName(" Rao ");
        r.setEmail("  Asha@Example.COM ");
        r.setPassword("secret123");
        r.setMobileNumber("9876543210");
        return r;
    }

    @Test
    void registerNormalizesFieldsAndHashesPassword() {
        UserResponse response = service.register(registerRequest());

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("asha@example.com");
        assertThat(saved.getValue().getFirstName()).isEqualTo("Asha");
        assertThat(saved.getValue().getPassword()).isNotEqualTo("secret123");
        assertThat(encoder.matches("secret123", saved.getValue().getPassword())).isTrue();
        assertThat(response.id()).isEqualTo("u1");
    }

    @Test
    void registerRejectsDuplicateEmail() {
        when(repository.existsByEmail("asha@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.register(registerRequest()))
                .isInstanceOf(DuplicateEmailException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void getUserByIdThrowsWhenMissing() {
        when(repository.findById("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getUserById("nope"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateRejectsEmailUsedByAnotherUser() {
        when(repository.findById("u1")).thenReturn(Optional.of(new User("A", "B", "a@x.com", "h", "9876543210")));
        when(repository.existsByEmailAndIdNot("taken@x.com", "u1")).thenReturn(true);

        UpdateUserRequest r = new UpdateUserRequest();
        r.setFirstName("A");
        r.setLastName("B");
        r.setEmail("taken@x.com");
        r.setMobileNumber("9876543210");

        assertThatThrownBy(() -> service.updateUser("u1", r))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void deleteRemovesExistingUser() {
        User user = new User("A", "B", "a@x.com", "h", "9876543210");
        when(repository.findById("u1")).thenReturn(Optional.of(user));

        service.deleteUser("u1");

        verify(repository).delete(user);
    }
}
