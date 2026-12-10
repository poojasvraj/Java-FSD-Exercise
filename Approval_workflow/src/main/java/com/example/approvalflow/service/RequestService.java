package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateRequestDto;
import com.example.approvalflow.dto.RequestActionDto;
import com.example.approvalflow.dto.RequestDecisionDto;
import com.example.approvalflow.dto.SubmitRequestDto;
import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ConflictException;
import com.example.approvalflow.exception.ForbiddenActionException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.ApprovalRequest.Decision;
import com.example.approvalflow.model.ApprovalRequest.DecisionActor;
import com.example.approvalflow.model.ApprovalRequest.HistoryEntry;
import com.example.approvalflow.model.ApprovalRequest.SlaInfo;
import com.example.approvalflow.model.ApprovalRequest.UserSnapshot;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

@Service
public class RequestService {

    private static final int MAX_NUMBER_ATTEMPTS = 5;

    private final RequestRepository requestRepository;
    private final UserService userService;
    private final RequestNumberGenerator numberGenerator;
    private final MongoTemplate mongoTemplate;

    public RequestService(RequestRepository requestRepository, UserService userService,
                          RequestNumberGenerator numberGenerator, MongoTemplate mongoTemplate) {
        this.requestRepository = requestRepository;
        this.userService = userService;
        this.numberGenerator = numberGenerator;
        this.mongoTemplate = mongoTemplate;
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

    /** DRAFT -> PENDING. Only the creator can submit, and the reviewer has to be someone else. */
    public ApprovalRequest submit(String id, SubmitRequestDto dto) {
        ApprovalRequest request = findRequest(id);
        requireStatus(request, RequestStatus.DRAFT);

        User submitter = userService.findActiveUser(dto.userId());
        if (!submitter.getId().equals(request.getCreatedBy().userId())) {
            throw new ForbiddenActionException("Only the person who created the request can submit it");
        }
        User reviewer = userService.findActiveUser(dto.reviewerUserId());
        if (reviewer.getRole() == Role.USER) {
            throw new BadRequestException(reviewer.getName() + " is not a reviewer");
        }
        if (reviewer.getId().equals(submitter.getId())) {
            throw new BadRequestException("You can't review your own request");
        }

        Instant now = Instant.now();
        request.setStatus(RequestStatus.PENDING);
        request.setSubmittedAt(now);
        request.setAssignedReviewer(new UserSnapshot(reviewer.getId(), reviewer.getName()));
        request.setSla(new SlaInfo(now.plus(slaFor(request)), false, null));
        addHistory(request, "SUBMITTED", RequestStatus.DRAFT, submitter,
                "Assigned to " + reviewer.getName(), now);
        ApprovalRequest saved = requestRepository.save(request);
        userService.adjustActiveRequestCount(saved.getCreatedBy().userId(), 1);
        return saved;
    }

    public ApprovalRequest approve(String id, RequestDecisionDto dto) {
        return decide(id, dto, RequestStatus.APPROVED);
    }

    public ApprovalRequest reject(String id, RequestDecisionDto dto) {
        if (dto.reason() == null || dto.reason().isBlank()) {
            throw new BadRequestException("Please give a reason when rejecting a request");
        }
        return decide(id, dto, RequestStatus.REJECTED);
    }

    /**
     * PENDING/ESCALATED -> APPROVED/REJECTED.
     * The assigned reviewer decides; an ADMIN can step in on anything.
     */
    private ApprovalRequest decide(String id, RequestDecisionDto dto, RequestStatus outcome) {
        ApprovalRequest request = findRequest(id);
        User reviewer = userService.findActiveUser(dto.reviewerUserId());

        if (reviewer.getRole() == Role.USER) {
            throw new ForbiddenActionException("Only reviewers or admins can approve or reject requests");
        }
        boolean isAssigned = request.getAssignedReviewer() != null
                && reviewer.getId().equals(request.getAssignedReviewer().userId());
        if (reviewer.getRole() == Role.REVIEWER && !isAssigned) {
            throw new ForbiddenActionException("This request is assigned to a different reviewer");
        }
        requireStatus(request, RequestStatus.PENDING, RequestStatus.ESCALATED);

        Instant now = Instant.now();
        RequestStatus from = request.getStatus();
        String reason = dto.reason() == null ? null : dto.reason().trim();
        request.setStatus(outcome);
        request.setDecision(new Decision(outcome.name(), actor(reviewer), reason, now));
        addHistory(request, outcome.name(), from, reviewer, reason, now);
        ApprovalRequest saved = requestRepository.save(request);
        userService.adjustActiveRequestCount(saved.getCreatedBy().userId(), -1);
        return saved;
    }

    /** PENDING -> ESCALATED, only once the SLA due date has passed. */
    public ApprovalRequest escalate(String id, RequestActionDto dto) {
        ApprovalRequest request = findRequest(id);
        User user = userService.findActiveUser(dto.userId());
        requireInvolved(request, user);
        requireStatus(request, RequestStatus.PENDING);

        Instant now = Instant.now();
        SlaInfo sla = request.getSla();
        if (sla == null || sla.dueAt() == null || now.isBefore(sla.dueAt())) {
            throw new ConflictException("The SLA for " + request.getRequestNo() + " hasn't been breached yet");
        }
        request.setSla(new SlaInfo(sla.dueAt(), true, now));
        request.setStatus(RequestStatus.ESCALATED);
        request.setEscalatedAt(now);
        addHistory(request, "ESCALATED", RequestStatus.PENDING, user,
                dto.remarks() == null ? "SLA breached" : dto.remarks().trim(), now);
        return requestRepository.save(request);
    }

    /** APPROVED/REJECTED -> CLOSED, by the creator or an admin. */
    public ApprovalRequest close(String id, RequestActionDto dto) {
        ApprovalRequest request = findRequest(id);
        User user = userService.findActiveUser(dto.userId());
        requireCreatorOrAdmin(request, user);
        requireStatus(request, RequestStatus.APPROVED, RequestStatus.REJECTED);

        Instant now = Instant.now();
        RequestStatus from = request.getStatus();
        request.setStatus(RequestStatus.CLOSED);
        request.setClosedAt(now);
        addHistory(request, "CLOSED", from, user, remarks(dto), now);
        return requestRepository.save(request);
    }

    /** Hides a CLOSED request from the default list without losing it. */
    public ApprovalRequest archive(String id, RequestActionDto dto) {
        ApprovalRequest request = findRequest(id);
        User user = userService.findActiveUser(dto.userId());
        requireCreatorOrAdmin(request, user);
        requireStatus(request, RequestStatus.CLOSED);
        if (request.isArchived()) {
            throw new ConflictException("Request " + request.getRequestNo() + " is already archived");
        }

        Instant now = Instant.now();
        request.setArchived(true);
        request.setArchivedAt(now);
        addHistory(request, "ARCHIVED", RequestStatus.CLOSED, user, remarks(dto), now);
        return requestRepository.save(request);
    }

    /**
     * Soft delete - the document stays in MongoDB with deleted=true.
     * Creators can only bin their own drafts; admins can remove anything.
     */
    public void delete(String id, RequestActionDto dto) {
        ApprovalRequest request = findRequest(id);
        User user = userService.findActiveUser(dto.userId());
        if (user.getRole() != Role.ADMIN) {
            requireCreatorOrAdmin(request, user);
            if (request.getStatus() != RequestStatus.DRAFT) {
                throw new ConflictException("Only DRAFT requests can be deleted by their creator");
            }
        }

        Instant now = Instant.now();
        request.setDeleted(true);
        request.setDeletedAt(now);
        addHistory(request, "DELETED", request.getStatus(), user, remarks(dto), now);
        requestRepository.save(request);
        if (isActive(request.getStatus())) {
            userService.adjustActiveRequestCount(request.getCreatedBy().userId(), -1);
        }
    }

    private static boolean isActive(RequestStatus status) {
        return status == RequestStatus.PENDING || status == RequestStatus.ESCALATED;
    }

    // How long a reviewer gets before the request counts as overdue.
    static Duration slaFor(ApprovalRequest request) {
        return switch (request.getPriority()) {
            case CRITICAL -> Duration.ofHours(4);
            case HIGH -> Duration.ofDays(1);
            case MEDIUM -> Duration.ofDays(2);
            case LOW -> Duration.ofDays(5);
        };
    }

    /** Normal listing: never shows soft-deleted requests, hides archived ones unless asked. */
    public Page<ApprovalRequest> search(RequestStatus status, RequestCategory category, RequestPriority priority,
                                        boolean includeArchived, Pageable pageable) {
        Criteria criteria = Criteria.where("deleted").ne(true);
        if (!includeArchived) {
            criteria = criteria.and("archived").ne(true);
        }
        if (status != null) {
            criteria = criteria.and("status").is(status.name());
        }
        if (category != null) {
            criteria = criteria.and("category").is(category.name());
        }
        if (priority != null) {
            criteria = criteria.and("priority").is(priority.name());
        }
        long total = mongoTemplate.count(new Query(criteria), ApprovalRequest.class);
        List<ApprovalRequest> page = mongoTemplate.find(new Query(criteria).with(pageable), ApprovalRequest.class);
        return new PageImpl<>(page, pageable, total);
    }

    public List<ApprovalRequest> getByCreator(String userId) {
        userService.findUser(userId); // 404 for an unknown user instead of an empty list
        return requestRepository.findByCreatedByUserIdAndDeletedFalse(userId);
    }

    public List<ApprovalRequest> getReviewerQueue(String reviewerId, RequestStatus status) {
        userService.findUser(reviewerId);
        return requestRepository.findByAssignedReviewerUserIdAndStatusAndDeletedFalse(reviewerId, status);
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

    private static void requireCreatorOrAdmin(ApprovalRequest request, User user) {
        if (user.getRole() != Role.ADMIN && !user.getId().equals(request.getCreatedBy().userId())) {
            throw new ForbiddenActionException("Only the creator or an admin can do this");
        }
    }

    private static String remarks(RequestActionDto dto) {
        return dto.remarks() == null || dto.remarks().isBlank() ? null : dto.remarks().trim();
    }

    // The creator, the assigned reviewer, or any admin.
    private static void requireInvolved(ApprovalRequest request, User user) {
        boolean isCreator = user.getId().equals(request.getCreatedBy().userId());
        boolean isReviewer = request.getAssignedReviewer() != null
                && user.getId().equals(request.getAssignedReviewer().userId());
        if (!isCreator && !isReviewer && user.getRole() != Role.ADMIN) {
            throw new ForbiddenActionException("You are not part of request " + request.getRequestNo());
        }
    }

    private static void requireStatus(ApprovalRequest request, RequestStatus... allowed) {
        if (!Arrays.asList(allowed).contains(request.getStatus())) {
            throw new ConflictException("Request " + request.getRequestNo() + " is " + request.getStatus()
                    + ", this action needs " + Arrays.toString(allowed));
        }
    }

    private static void addHistory(ApprovalRequest request, String action, RequestStatus from,
                                   User by, String remarks, Instant at) {
        request.getHistory().add(new HistoryEntry(action, from, request.getStatus(), actor(by), remarks, at));
        request.setUpdatedAt(at);
    }

    static DecisionActor actor(User user) {
        return new DecisionActor(user.getId(), user.getName(), user.getRole().name());
    }
}
