package com.example.approvalflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RequestDecisionDto(
        @NotBlank(message = "reviewerUserId is required") String reviewerUserId,
        @Size(max = 500, message = "Reason can be at most 500 characters") String reason
) {
}
