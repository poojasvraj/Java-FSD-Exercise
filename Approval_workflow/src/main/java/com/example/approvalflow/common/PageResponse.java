package com.example.approvalflow.common;

import org.springframework.data.domain.Page;

import java.util.List;

// Spring's Page doesn't serialize to a stable JSON shape, so we copy what we need.
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

    public static <T> PageResponse<T> from(Page<T> page) {
        return new PageResponse<>(page.getContent(), page.getNumber(), page.getSize(),
                page.getTotalElements(), page.getTotalPages());
    }
}
