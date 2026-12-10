package com.example.approvalflow.controller;

import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.ConflictException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
class UserControllerTest {

    private static final UserResponseDto ASHA = new UserResponseDto(
            "6744b0a1f1a2b3c4d5e6f004", "Asha Nair", "asha@approvalflow.test", Role.USER, true, 1);

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService userService;

    @Test
    void listNeverIncludesPasswordHash() throws Exception {
        when(userService.getAll()).thenReturn(List.of(ASHA));

        mvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].name").value("Asha Nair"))
                .andExpect(jsonPath("$.data[0].passwordHash").doesNotExist());
    }

    @Test
    void unknownUserIs404() throws Exception {
        when(userService.getById("missing")).thenThrow(new ResourceNotFoundException("User not found"));

        mvc.perform(get("/api/users/missing"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.path").value("/api/users/missing"));
    }

    @Test
    void createUserReturns201() throws Exception {
        when(userService.create(any())).thenReturn(ASHA);

        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Asha Nair\",\"email\":\"asha@approvalflow.test\",\"password\":\"secret123\",\"role\":\"USER\"}"))
                .andExpect(status().isCreated());
    }

    @Test
    void duplicateEmailIs409() throws Exception {
        when(userService.create(any())).thenThrow(new ConflictException("exists"));

        mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"A\",\"email\":\"asha@approvalflow.test\",\"password\":\"secret123\",\"role\":\"USER\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void deactivateUser() throws Exception {
        when(userService.setActive("6744b0a1f1a2b3c4d5e6f004", false)).thenReturn(
                new UserResponseDto(ASHA.id(), ASHA.name(), ASHA.email(), ASHA.role(), false, 1));

        mvc.perform(patch("/api/users/6744b0a1f1a2b3c4d5e6f004/active")
                        .contentType(MediaType.APPLICATION_JSON).content("{\"active\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("User deactivated"))
                .andExpect(jsonPath("$.data.active").value(false));
    }

    @Test
    void activeFlagIsRequired() throws Exception {
        mvc.perform(patch("/api/users/x/active").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.active").exists());
    }
}
