package com.example.approvalflow.controller;

import com.example.approvalflow.enums.RequestCategory;
import com.example.approvalflow.enums.RequestPriority;
import com.example.approvalflow.enums.RequestStatus;
import com.example.approvalflow.exception.ConflictException;
import com.example.approvalflow.exception.ForbiddenActionException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.ApprovalRequest;
import com.example.approvalflow.model.ApprovalRequest.UserSnapshot;
import com.example.approvalflow.service.RequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RequestController.class)
class RequestControllerTest {

    private static final String CREATE_BODY = """
            {"title":"New monitor for design team","description":"A 27-inch monitor for the design workstation.",
             "category":"IT","priority":"MEDIUM","createdByUserId":"6744b0a1f1a2b3c4d5e6f004"}
            """;

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private RequestService requestService;

    private static ApprovalRequest request(RequestStatus status) {
        ApprovalRequest r = new ApprovalRequest();
        r.setId("r14");
        r.setRequestNo("REQ-2026-000014");
        r.setTitle("New monitor for design team");
        r.setCategory(RequestCategory.IT);
        r.setPriority(RequestPriority.MEDIUM);
        r.setStatus(status);
        r.setCreatedBy(new UserSnapshot("6744b0a1f1a2b3c4d5e6f004", "Asha Nair"));
        return r;
    }

    @Test
    void createReturns201WithTheWrappedRequest() throws Exception {
        when(requestService.create(any())).thenReturn(request(RequestStatus.DRAFT));

        mvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.message").value("Request created"))
                .andExpect(jsonPath("$.data.requestNo").value("REQ-2026-000014"))
                .andExpect(jsonPath("$.data.status").value("DRAFT"));
    }

    @Test
    void blankTitleIsAFieldError() throws Exception {
        mvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_BODY.replace("New monitor for design team", " ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.path").value("/api/requests"))
                .andExpect(jsonPath("$.fieldErrors.title").value("Title is required"));
    }

    @Test
    void unknownCategoryIs400() throws Exception {
        mvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON)
                        .content(CREATE_BODY.replace("\"IT\"", "\"TRAVEL\"")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void unknownCreatorIs404() throws Exception {
        when(requestService.create(any())).thenThrow(new ResourceNotFoundException("User not found"));

        mvc.perform(post("/api/requests").contentType(MediaType.APPLICATION_JSON).content(CREATE_BODY))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("User not found"));
    }

    @Test
    void listPassesFiltersAndReturnsAPage() throws Exception {
        when(requestService.search(eq(RequestStatus.PENDING), isNull(), isNull(), eq(false), any()))
                .thenReturn(new PageImpl<>(List.of(request(RequestStatus.PENDING)), PageRequest.of(0, 20), 1));

        mvc.perform(get("/api/requests").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1))
                .andExpect(jsonPath("$.data.content[0].status").value("PENDING"));
    }

    @Test
    void approveByTheWrongPersonIs403() throws Exception {
        when(requestService.approve(eq("r14"), any())).thenThrow(new ForbiddenActionException("nope"));

        mvc.perform(post("/api/requests/r14/approve").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewerUserId\":\"6744b0a1f1a2b3c4d5e6f005\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void approvingTwiceIs409() throws Exception {
        when(requestService.approve(eq("r14"), any())).thenThrow(new ConflictException("already approved"));

        mvc.perform(post("/api/requests/r14/approve").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewerUserId\":\"6744b0a1f1a2b3c4d5e6f002\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void decisionWithoutReviewerIs400() throws Exception {
        mvc.perform(post("/api/requests/r14/reject").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reviewerUserId").exists());
    }

    @Test
    void submitReturnsThePendingRequest() throws Exception {
        when(requestService.submit(eq("r14"), any())).thenReturn(request(RequestStatus.PENDING));

        mvc.perform(post("/api/requests/r14/submit").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"userId\":\"a\",\"reviewerUserId\":\"b\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("PENDING"));
    }

    @Test
    void deleteTakesTheUserFromTheQueryString() throws Exception {
        mvc.perform(delete("/api/requests/r14").param("userId", "6744b0a1f1a2b3c4d5e6f001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message").value("Request deleted"));

        verify(requestService).delete(eq("r14"), argThat(dto -> dto.userId().equals("6744b0a1f1a2b3c4d5e6f001")));
    }

    @Test
    void wrongContentTypeIs415() throws Exception {
        mvc.perform(post("/api/requests").contentType(MediaType.TEXT_PLAIN).content("x"))
                .andExpect(status().isUnsupportedMediaType());
    }
}
