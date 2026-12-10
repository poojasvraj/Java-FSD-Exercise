package com.training.user_registration.controller;

import com.training.user_registration.dto.UserResponse;
import com.training.user_registration.exception.DuplicateEmailException;
import com.training.user_registration.exception.ResourceNotFoundException;
import com.training.user_registration.service.UserService;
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

    private static final String VALID_BODY = """
            {"firstName":"Asha","lastName":"Rao","email":"asha@example.com",
             "password":"secret123","mobileNumber":"9876543210"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private UserService userService;

    @Test
    void registerReturns201WithoutPassword() throws Exception {
        when(userService.register(any())).thenReturn(
                new UserResponse("u1", "Asha", "Rao", "asha@example.com", "9876543210"));

        mvc.perform(post("/api/users/register").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value("u1"))
                .andExpect(jsonPath("$.data.password").doesNotExist());
    }

    @Test
    void registerReturns400ForInvalidFields() throws Exception {
        mvc.perform(post("/api/users/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bad\",\"mobileNumber\":\"12\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.email").exists())
                .andExpect(jsonPath("$.validationErrors.mobileNumber").exists())
                .andExpect(jsonPath("$.validationErrors.password").exists());
    }

    @Test
    void registerReturns400ForMalformedJson() throws Exception {
        mvc.perform(post("/api/users/register").contentType(MediaType.APPLICATION_JSON).content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Malformed request"));
    }

    @Test
    void wrongContentTypeReturns415NotServerError() throws Exception {
        mvc.perform(post("/api/users/register").contentType(MediaType.TEXT_PLAIN).content("hi"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void unsupportedMethodReturns405() throws Exception {
        mvc.perform(patch("/api/users/u1"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void registerReturns409ForDuplicateEmail() throws Exception {
        when(userService.register(any())).thenThrow(new DuplicateEmailException("exists"));

        mvc.perform(post("/api/users/register").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict());
    }

    @Test
    void getAllReturnsUsers() throws Exception {
        when(userService.getAllUsers()).thenReturn(List.of(
                new UserResponse("u1", "Asha", "Rao", "asha@example.com", "9876543210")));

        mvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].email").value("asha@example.com"));
    }

    @Test
    void getByIdReturns404WhenMissing() throws Exception {
        when(userService.getUserById("nope")).thenThrow(new ResourceNotFoundException("missing"));

        mvc.perform(get("/api/users/nope"))
                .andExpect(status().isNotFound());
    }

    @Test
    void deleteReturns200() throws Exception {
        mvc.perform(delete("/api/users/u1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("User deleted successfully"));
    }
}
