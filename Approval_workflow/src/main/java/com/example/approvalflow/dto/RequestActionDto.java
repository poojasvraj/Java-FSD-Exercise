package com.example.approvalflow.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Used by escalate / close / archive / delete - who did it and an optional note.
public record RequestActionDto(
        @NotBlank(message = "userId is required") String userId,
        @Size(max = 500, message = "Remarks can be at most 500 characters") String remarks
) {
}
