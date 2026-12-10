package com.example.approvalflow.dto;

import jakarta.validation.constraints.NotBlank;

public record SubmitRequestDto(
        @NotBlank(message = "userId is required") String userId,
        @NotBlank(message = "reviewerUserId is required") String reviewerUserId
) {
}
