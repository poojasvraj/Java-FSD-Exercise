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
import com.example.approvalflow.model.ApprovalRequest.SlaInfo;
import com.example.approvalflow.model.ApprovalRequest.UserSnapshot;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.RequestRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class RequestServiceTest {

    private RequestRepository repository;
    private UserService userService;
    private RequestNumberGenerator numberGenerator;
    private RequestService service;

    private final User asha = user("u-asha", "Asha Nair", Role.USER);
    private final User karan = user("u-karan", "Karan Mehta", Role.USER);
    private final User ravi = user("u-ravi", "Ravi Kumar", Role.REVIEWER);
    private final User meena = user("u-meena", "Meena Iyer", Role.REVIEWER);
    private final User priya = user("u-priya", "Priya Sharma", Role.ADMIN);

    @BeforeEach
    void setUp() {
        repository = mock(RequestRepository.class);
        userService = mock(UserService.class);
        numberGenerator = mock(RequestNumberGenerator.class);
        service = new RequestService(repository, userService, numberGenerator, mock(MongoTemplate.class));

        for (User u : new User[]{asha, karan, ravi, meena, priya}) {
            when(userService.findActiveUser(u.getId())).thenReturn(u);
        }
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(repository.insert(any(ApprovalRequest.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static User user(String id, String name, Role role) {
        User u = new User(name, id + "@test", "hash", role);
        u.setId(id);
        return u;
    }

    private ApprovalRequest stored(RequestStatus status) {
        ApprovalRequest r = new ApprovalRequest();
        r.setId("r1");
        r.setRequestNo("REQ-2026-000001");
        r.setPriority(RequestPriority.MEDIUM);
        r.setStatus(status);
        r.setCreatedBy(new UserSnapshot(asha.getId(), asha.getName()));
        if (status != RequestStatus.DRAFT) {
            r.setAssignedReviewer(new UserSnapshot(ravi.getId(), ravi.getName()));
            r.setSla(new SlaInfo(Instant.now().plus(Duration.ofDays(1)), false, null));
        }
        when(repository.findById("r1")).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void createStartsAsDraftWithNumberAndHistory() {
        when(numberGenerator.next()).thenReturn("REQ-2026-000014");

        ApprovalRequest created = service.create(new CreateRequestDto(" New monitor ", "27 inch",
                RequestCategory.IT, RequestPriority.MEDIUM, asha.getId()));

        assertThat(created.getStatus()).isEqualTo(RequestStatus.DRAFT);
        assertThat(created.getRequestNo()).isEqualTo("REQ-2026-000014");
        assertThat(created.getTitle()).isEqualTo("New monitor");
        assertThat(created.getCreatedBy().name()).isEqualTo("Asha Nair");
        assertThat(created.getHistory()).singleElement()
                .satisfies(h -> assertThat(h.action()).isEqualTo("CREATED"));
    }

    @Test
    void createTriesTheNextNumberWhenOneIsTaken() {
        when(numberGenerator.next()).thenReturn("REQ-2026-000014", "REQ-2026-000015");
        when(repository.insert(any(ApprovalRequest.class)))
                .thenThrow(new DuplicateKeyException("taken"))
                .thenAnswer(inv -> inv.getArgument(0));

        ApprovalRequest created = service.create(new CreateRequestDto("t", "d",
                RequestCategory.IT, RequestPriority.LOW, asha.getId()));

        assertThat(created.getRequestNo()).isEqualTo("REQ-2026-000015");
    }

    @Test
    void submitMovesToPendingWithReviewerAndSla() {
        ApprovalRequest request = stored(RequestStatus.DRAFT);

        service.submit("r1", new SubmitRequestDto(asha.getId(), meena.getId()));

        assertThat(request.getStatus()).isEqualTo(RequestStatus.PENDING);
        assertThat(request.getAssignedReviewer().name()).isEqualTo("Meena Iyer");
        assertThat(Duration.between(request.getSubmittedAt(), request.getSla().dueAt())).isEqualTo(Duration.ofDays(2));
        verify(userService).adjustActiveRequestCount(asha.getId(), 1);
    }

    @Test
    void onlyTheCreatorCanSubmit() {
        stored(RequestStatus.DRAFT);

        assertThatThrownBy(() -> service.submit("r1", new SubmitRequestDto(karan.getId(), ravi.getId())))
                .isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void cannotSubmitToSomeoneWhoIsNotAReviewer() {
        stored(RequestStatus.DRAFT);

        assertThatThrownBy(() -> service.submit("r1", new SubmitRequestDto(asha.getId(), karan.getId())))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void assignedReviewerCanApprove() {
        ApprovalRequest request = stored(RequestStatus.PENDING);

        service.approve("r1", new RequestDecisionDto(ravi.getId(), "looks fine"));

        assertThat(request.getStatus()).isEqualTo(RequestStatus.APPROVED);
        assertThat(request.getDecision().outcome()).isEqualTo("APPROVED");
        assertThat(request.getDecision().by().name()).isEqualTo("Ravi Kumar");
        verify(userService).adjustActiveRequestCount(asha.getId(), -1);
    }

    @Test
    void anotherReviewerCannotApproveButAnAdminCan() {
        ApprovalRequest request = stored(RequestStatus.ESCALATED);

        assertThatThrownBy(() -> service.approve("r1", new RequestDecisionDto(meena.getId(), null)))
                .isInstanceOf(ForbiddenActionException.class);

        service.approve("r1", new RequestDecisionDto(priya.getId(), null));
        assertThat(request.getStatus()).isEqualTo(RequestStatus.APPROVED);
    }

    @Test
    void plainUsersCannotApprove() {
        stored(RequestStatus.PENDING);

        assertThatThrownBy(() -> service.approve("r1", new RequestDecisionDto(karan.getId(), null)))
                .isInstanceOf(ForbiddenActionException.class);
    }

    @Test
    void cannotApproveSomethingThatIsNotPending() {
        stored(RequestStatus.APPROVED);

        assertThatThrownBy(() -> service.approve("r1", new RequestDecisionDto(ravi.getId(), null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void rejectNeedsAReason() {
        stored(RequestStatus.PENDING);

        assertThatThrownBy(() -> service.reject("r1", new RequestDecisionDto(ravi.getId(), "  ")))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void escalateOnlyAfterTheSlaIsBreached() {
        ApprovalRequest request = stored(RequestStatus.PENDING);

        assertThatThrownBy(() -> service.escalate("r1", new RequestActionDto(asha.getId(), null)))
                .isInstanceOf(ConflictException.class);

        Instant due = Instant.now().minus(Duration.ofHours(1));
        request.setSla(new SlaInfo(due, false, null));
        service.escalate("r1", new RequestActionDto(asha.getId(), null));

        assertThat(request.getStatus()).isEqualTo(RequestStatus.ESCALATED);
        assertThat(request.getSla().breached()).isTrue();
        assertThat(request.getSla().dueAt()).isEqualTo(due);
        assertThat(request.getEscalatedAt()).isNotNull();
    }

    @Test
    void closeThenArchive() {
        ApprovalRequest request = stored(RequestStatus.REJECTED);

        service.close("r1", new RequestActionDto(asha.getId(), null));
        service.archive("r1", new RequestActionDto(priya.getId(), "old"));

        assertThat(request.getStatus()).isEqualTo(RequestStatus.CLOSED);
        assertThat(request.isArchived()).isTrue();
        assertThat(request.getHistory()).extracting(h -> h.action()).containsExactly("CLOSED", "ARCHIVED");
    }

    @Test
    void creatorCanOnlyDeleteDrafts() {
        stored(RequestStatus.PENDING);

        assertThatThrownBy(() -> service.delete("r1", new RequestActionDto(asha.getId(), null)))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void adminDeleteIsSoftAndFreesTheActiveSlot() {
        ApprovalRequest request = stored(RequestStatus.PENDING);

        service.delete("r1", new RequestActionDto(priya.getId(), "duplicate"));

        assertThat(request.isDeleted()).isTrue();
        assertThat(request.getDeletedAt()).isNotNull();
        verify(repository, never()).delete(any());
        verify(userService).adjustActiveRequestCount(asha.getId(), -1);
    }

    @Test
    void deletedRequestsAreNotFound() {
        stored(RequestStatus.DRAFT).setDeleted(true);

        assertThatThrownBy(() -> service.getById("r1")).isInstanceOf(ResourceNotFoundException.class);
        verify(userService, never()).adjustActiveRequestCount(anyString(), anyInt());
    }
}
