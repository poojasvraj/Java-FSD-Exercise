package com.example.approvalflow.service;

import com.example.approvalflow.repository.RequestRepository;
import org.springframework.stereotype.Component;

import java.time.Year;
import java.time.ZoneOffset;

/**
 * Builds the next REQ-yyyy-nnnnnn number from the highest one already stored.
 * Two requests created at the same moment can still get the same number, but the
 * unique index on requestNo rejects the second insert and RequestService retries it.
 * That keeps us at two collections without a separate counter collection.
 */
@Component
public class RequestNumberGenerator {

    private final RequestRepository requestRepository;

    public RequestNumberGenerator(RequestRepository requestRepository) {
        this.requestRepository = requestRepository;
    }

    public String next() {
        String prefix = "REQ-" + Year.now(ZoneOffset.UTC) + "-";
        long nextNumber = requestRepository.findTopByRequestNoStartingWithOrderByRequestNoDesc(prefix)
                .map(latest -> Long.parseLong(latest.getRequestNo().substring(prefix.length())) + 1)
                .orElse(1L);
        return prefix + String.format("%06d", nextNumber);
    }
}
