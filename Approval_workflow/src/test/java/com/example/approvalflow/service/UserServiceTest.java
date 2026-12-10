package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateUserDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ConflictException;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserServiceTest {

    private UserRepository repository;
    private UserService service;
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();

    @BeforeEach
    void setUp() {
        repository = mock(UserRepository.class);
        service = new UserService(repository, encoder, mock(MongoTemplate.class));
        when(repository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createLowercasesEmailAndStoresOnlyAHash() {
        service.create(new CreateUserDto(" Neha ", " Neha@Test.COM ", "secret123", Role.REVIEWER));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("neha@test.com");
        assertThat(saved.getValue().isActive()).isTrue();
        assertThat(encoder.matches("secret123", saved.getValue().getPasswordHash())).isTrue();
    }

    @Test
    void createRejectsAnEmailThatIsAlreadyUsed() {
        when(repository.existsByEmail("asha@test.com")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CreateUserDto("A", "asha@test.com", "secret123", Role.USER)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void inactiveUsersCannotBeUsedForWorkflowActions() {
        User suresh = new User("Suresh Babu", "s@test.com", "hash", Role.USER);
        suresh.setActive(false);
        when(repository.findById("u7")).thenReturn(Optional.of(suresh));

        assertThatThrownBy(() -> service.findActiveUser("u7")).isInstanceOf(BadRequestException.class);
    }

    @Test
    void setActiveFlipsTheFlag() {
        User asha = new User("Asha", "a@test.com", "hash", Role.USER);
        when(repository.findById("u4")).thenReturn(Optional.of(asha));

        assertThat(service.setActive("u4", false).active()).isFalse();
    }
}
