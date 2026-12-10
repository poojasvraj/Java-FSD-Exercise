package com.example.approvalflow.controller;

import com.example.approvalflow.common.ApiResponse;
import com.example.approvalflow.dto.CreateUserDto;
import com.example.approvalflow.dto.UpdateActiveDto;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "List users (password hashes are never returned)")
    @GetMapping
    public ResponseEntity<ApiResponse<List<UserResponseDto>>> getAll() {
        return ResponseEntity.ok(ApiResponse.success("Users fetched", userService.getAll()));
    }

    @Operation(summary = "Get one user")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<UserResponseDto>> getById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success("User fetched", userService.getById(id)));
    }

    @Operation(summary = "Create a user")
    @PostMapping
    public ResponseEntity<ApiResponse<UserResponseDto>> create(@Valid @RequestBody CreateUserDto dto) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("User created", userService.create(dto)));
    }

    @Operation(summary = "Activate or deactivate a user")
    @PatchMapping("/{id}/active")
    public ResponseEntity<ApiResponse<UserResponseDto>> setActive(@PathVariable String id,
                                                                 @Valid @RequestBody UpdateActiveDto dto) {
        UserResponseDto user = userService.setActive(id, dto.active());
        return ResponseEntity.ok(ApiResponse.success(dto.active() ? "User activated" : "User deactivated", user));
    }
}
