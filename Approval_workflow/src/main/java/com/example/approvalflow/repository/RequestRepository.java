package com.example.approvalflow.repository;

import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.model.ApprovalRequest;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface RequestRepository extends MongoRepository<ApprovalRequest, String> {

    Optional<ApprovalRequest> findByRequestNo(String requestNo);

    // CreatedByUserId walks into the embedded createdBy.userId field
    List<ApprovalRequest> findByCreatedByUserIdAndDeletedFalse(String userId);

    List<ApprovalRequest> findByAssignedReviewerUserIdAndStatusAndDeletedFalse(
            String reviewerId, RequestStatus status);

    boolean existsByRequestNo(String requestNo);

    // requestNo is zero padded, so the string sort is also the numeric sort
    Optional<ApprovalRequest> findTopByRequestNoStartingWithOrderByRequestNoDesc(String prefix);
}
