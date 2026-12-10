package com.training.employeemanagement.service;

import com.training.employeemanagement.dto.EmployeeRequest;
import com.training.employeemanagement.dto.EmployeeResponse;
import com.training.employeemanagement.exception.DuplicateEmailException;
import com.training.employeemanagement.exception.ResourceNotFoundException;
import com.training.employeemanagement.model.Employee;
import com.training.employeemanagement.repository.EmployeeRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class EmployeeServiceTest {

    private EmployeeRepository repository;
    private EmployeeService service;

    @BeforeEach
    void setUp() {
        repository = mock(EmployeeRepository.class);
        service = new EmployeeService(repository);
        when(repository.save(any(Employee.class))).thenAnswer(inv -> {
            Employee e = inv.getArgument(0);
            if (e.getId() == null) e.setId("e1");
            return e;
        });
    }

    private EmployeeRequest request(String email) {
        EmployeeRequest r = new EmployeeRequest();
        r.setFirstName(" Ravi ");
        r.setLastName(" Kumar ");
        r.setEmail(email);
        r.setDepartment(" Engineering ");
        r.setDesignation(" Developer ");
        r.setSalary(50000);
        r.setMobileNumber("9876543210");
        return r;
    }

    private Employee existing() {
        return new Employee("Ravi", "Kumar", "ravi@x.com", "Engineering", "Developer", 50000, "9876543210");
    }

    @Test
    void addEmployeeTrimsAndNormalizes() {
        EmployeeResponse response = service.addEmployee(request(" Ravi@X.com "));

        ArgumentCaptor<Employee> saved = ArgumentCaptor.forClass(Employee.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("ravi@x.com");
        assertThat(saved.getValue().getDepartment()).isEqualTo("Engineering");
        assertThat(response.id()).isEqualTo("e1");
    }

    @Test
    void addEmployeeRejectsDuplicateEmail() {
        when(repository.existsByEmail("ravi@x.com")).thenReturn(true);

        assertThatThrownBy(() -> service.addEmployee(request("ravi@x.com")))
                .isInstanceOf(DuplicateEmailException.class);
        verify(repository, never()).save(any());
    }

    @Test
    void getAllWithoutDepartmentReturnsEveryone() {
        when(repository.findAll()).thenReturn(List.of(existing()));

        assertThat(service.getAllEmployees(null)).hasSize(1);
        assertThat(service.getAllEmployees("  ")).hasSize(1);
        verify(repository, never()).findByDepartmentIgnoreCase(any());
    }

    @Test
    void getAllWithDepartmentFilters() {
        when(repository.findByDepartmentIgnoreCase("engineering")).thenReturn(List.of(existing()));

        assertThat(service.getAllEmployees(" engineering ")).hasSize(1);
        verify(repository, never()).findAll();
    }

    @Test
    void getByIdThrowsWhenMissing() {
        when(repository.findById("nope")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getEmployeeById("nope"))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateRejectsEmailUsedByAnotherEmployee() {
        when(repository.findById("e1")).thenReturn(Optional.of(existing()));
        when(repository.existsByEmailAndIdNot("taken@x.com", "e1")).thenReturn(true);

        assertThatThrownBy(() -> service.updateEmployee("e1", request("taken@x.com")))
                .isInstanceOf(DuplicateEmailException.class);
    }

    @Test
    void deleteRemovesExistingEmployee() {
        Employee employee = existing();
        when(repository.findById("e1")).thenReturn(Optional.of(employee));

        service.deleteEmployee("e1");

        verify(repository).delete(employee);
    }
}
