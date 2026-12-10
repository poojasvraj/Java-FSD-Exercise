package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.ApprovalRequest.DecisionActor;
import com.example.approvalflow.model.ApprovalRequest.HistoryEntry;
import com.example.approvalflow.model.ApprovalRequest.UserSnapshot;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.time.Instant;

@Service
public class RequestService {

    private static final int MAX_NUMBER_ATTEMPTS = 5;

    private final RequestRepository requestRepository;
    private final UserService userService;
    private final RequestNumberGenerator numberGenerator;

    public RequestService(RequestRepository requestRepository, UserService userService,
                          RequestNumberGenerator numberGenerator) {
        this.requestRepository = requestRepository;
        this.userService = userService;
        this.numberGenerator = numberGenerator;
    }

    public ApprovalRequest create(CreateRequestDto dto) {
        User creator = userService.findActiveUser(dto.createdByUserId());
        Instant now = Instant.now();

        ApprovalRequest request = new ApprovalRequest();
        request.setTitle(dto.title().trim());
        request.setDescription(dto.description().trim());
        request.setCategory(dto.category());
        request.setPriority(dto.priority());
        request.setStatus(RequestStatus.DRAFT);
        request.setCreatedBy(new UserSnapshot(creator.getId(), creator.getName()));
        request.setCreatedAt(now);
        request.setUpdatedAt(now);
        request.getHistory().add(new HistoryEntry("CREATED", null, RequestStatus.DRAFT,
                actor(creator), null, now));

        for (int attempt = 1; ; attempt++) {
            request.setRequestNo(numberGenerator.next());
            try {
                return requestRepository.insert(request);
            } catch (DuplicateKeyException clash) {
                if (attempt == MAX_NUMBER_ATTEMPTS) {
                    throw clash;
                }
                // someone else took this number a moment ago - clear what insert filled in and go again
                request.setId(null);
                request.setVersion(null);
            }
        }
    }

    public ApprovalRequest getById(String id) {
        return findRequest(id);
    }

    // Soft-deleted requests behave as if they don't exist.
    ApprovalRequest findRequest(String id) {
        return requestRepository.findById(id)
                .filter(r -> !r.isDeleted())
                .orElseThrow(() -> new ResourceNotFoundException("Request not found with id: " + id));
    }

    static DecisionActor actor(User user) {
        return new DecisionActor(user.getId(), user.getName(), user.getRole().name());
    }
}
