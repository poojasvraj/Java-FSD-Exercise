package com.training.employeemanagement.controller;

import com.training.employeemanagement.dto.EmployeeResponse;
import com.training.employeemanagement.exception.DuplicateEmailException;
import com.training.employeemanagement.exception.ResourceNotFoundException;
import com.training.employeemanagement.service.EmployeeService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(EmployeeController.class)
class EmployeeControllerTest {

    private static final String VALID_BODY = """
            {"firstName":"Ravi","lastName":"Kumar","email":"ravi@x.com","department":"Engineering",
             "designation":"Developer","salary":50000,"mobileNumber":"9876543210"}
            """;

    private static final EmployeeResponse RAVI = new EmployeeResponse(
            "e1", "Ravi", "Kumar", "ravi@x.com", "Engineering", "Developer", 50000, "9876543210");

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EmployeeService employeeService;

    @Test
    void addReturns201() throws Exception {
        when(employeeService.addEmployee(any())).thenReturn(RAVI);

        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value("e1"));
    }

    @Test
    void addReturns400ForInvalidFields() throws Exception {
        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bad\",\"salary\":-1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Validation failed"))
                .andExpect(jsonPath("$.validationErrors.salary").exists())
                .andExpect(jsonPath("$.validationErrors.email").exists());
    }

    @Test
    void addReturns400ForMalformedJson() throws Exception {
        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content("{oops"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Malformed request"));
    }

    @Test
    void wrongContentTypeReturns415NotServerError() throws Exception {
        mvc.perform(post("/api/employees").contentType(MediaType.TEXT_PLAIN).content("hi"))
                .andExpect(status().isUnsupportedMediaType());
    }

    @Test
    void unsupportedMethodReturns405() throws Exception {
        mvc.perform(patch("/api/employees/e1"))
                .andExpect(status().isMethodNotAllowed());
    }

    @Test
    void addReturns409ForDuplicateEmail() throws Exception {
        when(employeeService.addEmployee(any())).thenThrow(new DuplicateEmailException("exists"));

        mvc.perform(post("/api/employees").contentType(MediaType.APPLICATION_JSON).content(VALID_BODY))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("exists"));
    }

    @Test
    void getAllPassesDepartmentFilter() throws Exception {
        when(employeeService.getAllEmployees(eq("Engineering"))).thenReturn(List.of(RAVI));

        mvc.perform(get("/api/employees").param("department", "Engineering"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].department").value("Engineering"));
    }

    @Test
    void getByIdReturns404WhenMissing() throws Exception {
        when(employeeService.getEmployeeById("nope")).thenThrow(new ResourceNotFoundException("missing"));

        mvc.perform(get("/api/employees/nope"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void deleteReturns204() throws Exception {
        mvc.perform(delete("/api/employees/e1"))
                .andExpect(status().isNoContent());
    }
}
