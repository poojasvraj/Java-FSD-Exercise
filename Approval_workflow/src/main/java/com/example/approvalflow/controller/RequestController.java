package com.example.approvalflow.controller;

import com.example.approvalflow.common.ApiResponse;
import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.service.RequestService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/requests")
public class RequestController {

    private final RequestService requestService;

    public RequestController(RequestService requestService) {
        this.requestService = requestService;
    }

    @Operation(summary = "Create a request as DRAFT")
    @PostMapping
    public ResponseEntity<ApiResponse<RequestResponseDto>> create(@Valid @RequestBody CreateRequestDto dto) {
        var saved = requestService.create(dto);
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success("Request created", RequestResponseDto.from(saved)));
    }

    @Operation(summary = "Get request details including history")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RequestResponseDto>> getById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success("Request fetched",
                RequestResponseDto.from(requestService.getById(id))));
    }
}
