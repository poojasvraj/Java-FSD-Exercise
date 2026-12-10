package com.example.approvalflow.dto;

import jakarta.validation.constraints.NotNull;

public record UpdateActiveDto(@NotNull(message = "active must be true or false") Boolean active) {
}
