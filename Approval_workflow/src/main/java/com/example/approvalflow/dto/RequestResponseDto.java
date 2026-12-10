package com.example.approvalflow.dto;

import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.ApprovalRequest.Decision;
import com.example.approvalflow.model.ApprovalRequest.HistoryEntry;
import com.example.approvalflow.model.ApprovalRequest.SlaInfo;
import com.example.approvalflow.model.ApprovalRequest.UserSnapshot;

import java.time.Instant;
import java.util.List;

public record RequestResponseDto(
        String id,
        String requestNo,
        String title,
        String description,
        RequestCategory category,
        RequestPriority priority,
        RequestStatus status,
        UserSnapshot createdBy,
        UserSnapshot assignedReviewer,
        Instant submittedAt,
        SlaInfo sla,
        Instant escalatedAt,
        Decision decision,
        Instant closedAt,
        boolean archived,
        Instant archivedAt,
        List<HistoryEntry> history,
        Instant createdAt,
        Instant updatedAt
) {
    public static RequestResponseDto from(ApprovalRequest r) {
        return new RequestResponseDto(r.getId(), r.getRequestNo(), r.getTitle(), r.getDescription(),
                r.getCategory(), r.getPriority(), r.getStatus(), r.getCreatedBy(), r.getAssignedReviewer(),
                r.getSubmittedAt(), r.getSla(), r.getEscalatedAt(), r.getDecision(), r.getClosedAt(),
                r.isArchived(), r.getArchivedAt(), r.getHistory(), r.getCreatedAt(), r.getUpdatedAt());
    }
}
