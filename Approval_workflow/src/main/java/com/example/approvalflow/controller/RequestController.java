package com.example.approvalflow.controller;

import com.example.approvalflow.common.ApiResponse;
import com.example.approvalflow.common.PageResponse;
import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestActionDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.RequestResponseDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.service.RequestService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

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

    @Operation(summary = "List requests with optional filters, newest first")
    @GetMapping
    public ResponseEntity<ApiResponse<PageResponse<RequestResponseDto>>> list(
            @RequestParam(required = false) RequestStatus status,
            @RequestParam(required = false) RequestCategory category,
            @RequestParam(required = false) RequestPriority priority,
            @RequestParam(defaultValue = "false") boolean includeArchived,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        var pageable = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.DESC, "createdAt"));
        var result = requestService.search(status, category, priority, includeArchived, pageable)
                .map(RequestResponseDto::from);
        return ResponseEntity.ok(ApiResponse.success("Requests fetched", PageResponse.from(result)));
    }

    @Operation(summary = "Requests raised by one user")
    @GetMapping("/by-user/{userId}")
    public ResponseEntity<ApiResponse<List<RequestResponseDto>>> byUser(@PathVariable String userId) {
        return ResponseEntity.ok(ApiResponse.success("Requests fetched",
                toDtos(requestService.getByCreator(userId))));
    }

    @Operation(summary = "A reviewer's queue (PENDING by default)")
    @GetMapping("/by-reviewer/{reviewerId}")
    public ResponseEntity<ApiResponse<List<RequestResponseDto>>> byReviewer(
            @PathVariable String reviewerId,
            @RequestParam(defaultValue = "PENDING") RequestStatus status) {
        return ResponseEntity.ok(ApiResponse.success("Requests fetched",
                toDtos(requestService.getReviewerQueue(reviewerId, status))));
    }

    @Operation(summary = "Get request details including history")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<RequestResponseDto>> getById(@PathVariable String id) {
        return ResponseEntity.ok(ApiResponse.success("Request fetched",
                RequestResponseDto.from(requestService.getById(id))));
    }

    @Operation(summary = "Submit a DRAFT for review (DRAFT -> PENDING)")
    @PostMapping("/{id}/submit")
    public ResponseEntity<ApiResponse<RequestResponseDto>> submit(@PathVariable String id,
                                                                  @Valid @RequestBody SubmitRequestDto dto) {
        return ResponseEntity.ok(ApiResponse.success("Request submitted",
                RequestResponseDto.from(requestService.submit(id, dto))));
    }

    @Operation(summary = "Approve a PENDING or ESCALATED request")
    @PostMapping("/{id}/approve")
    public ResponseEntity<ApiResponse<RequestResponseDto>> approve(@PathVariable String id,
                                                                   @Valid @RequestBody RequestDecisionDto dto) {
        return ResponseEntity.ok(ApiResponse.success("Request approved",
                RequestResponseDto.from(requestService.approve(id, dto))));
    }

    @Operation(summary = "Reject a PENDING or ESCALATED request (reason required)")
    @PostMapping("/{id}/reject")
    public ResponseEntity<ApiResponse<RequestResponseDto>> reject(@PathVariable String id,
                                                                  @Valid @RequestBody RequestDecisionDto dto) {
        return ResponseEntity.ok(ApiResponse.success("Request rejected",
                RequestResponseDto.from(requestService.reject(id, dto))));
    }

    @Operation(summary = "Escalate a PENDING request whose SLA has passed")
    @PostMapping("/{id}/escalate")
    public ResponseEntity<ApiResponse<RequestResponseDto>> escalate(@PathVariable String id,
                                                                    @Valid @RequestBody RequestActionDto dto) {
        return ResponseEntity.ok(ApiResponse.success("Request escalated",
                RequestResponseDto.from(requestService.escalate(id, dto))));
    }

    @Operation(summary = "Close an APPROVED or REJECTED request")
    @PostMapping("/{id}/close")
    public ResponseEntity<ApiResponse<RequestResponseDto>> close(@PathVariable String id,
                                                                 @Valid @RequestBody RequestActionDto dto) {
        return ResponseEntity.ok(ApiResponse.success("Request closed",
                RequestResponseDto.from(requestService.close(id, dto))));
    }

    @Operation(summary = "Archive a CLOSED request")
    @PostMapping("/{id}/archive")
    public ResponseEntity<ApiResponse<RequestResponseDto>> archive(@PathVariable String id,
                                                                   @Valid @RequestBody RequestActionDto dto) {
        return ResponseEntity.ok(ApiResponse.success("Request archived",
                RequestResponseDto.from(requestService.archive(id, dto))));
    }

    @Operation(summary = "Soft delete a request (it stays in the database, flagged as deleted)")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> delete(@PathVariable String id,
                                                    @RequestParam String userId,
                                                    @RequestParam(required = false) String remarks) {
        requestService.delete(id, new RequestActionDto(userId, remarks));
        return ResponseEntity.ok(ApiResponse.success("Request deleted", null));
    }

    private static List<RequestResponseDto> toDtos(List<ApprovalRequest> requests) {
        return requests.stream().map(RequestResponseDto::from).toList();
    }
}
