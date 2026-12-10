package com.training.employeemanagement.service;

import com.training.employeemanagement.dto.EmployeeRequest;
import com.training.employeemanagement.dto.EmployeeResponse;
import com.training.employeemanagement.exception.DuplicateEmailException;
import com.training.employeemanagement.exception.ResourceNotFoundException;
import com.training.employeemanagement.model.Employee;
import com.training.employeemanagement.repository.EmployeeRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class EmployeeService {

    private final EmployeeRepository employeeRepository;

    public EmployeeService(EmployeeRepository employeeRepository) {
        this.employeeRepository = employeeRepository;
    }

    public EmployeeResponse addEmployee(EmployeeRequest request) {
        String email = normalizeEmail(request.getEmail());

        if (employeeRepository.existsByEmail(email)) {
            throw new DuplicateEmailException(
                    "An employee with this email already exists");
        }

        Employee employee = new Employee(
                request.getFirstName().trim(),
                request.getLastName().trim(),
                email,
                request.getDepartment().trim(),
                request.getDesignation().trim(),
                request.getSalary(),
                request.getMobileNumber()
        );

        return toResponse(employeeRepository.save(employee));
    }

    public List<EmployeeResponse> getAllEmployees(String department) {
        List<Employee> employees = (department == null || department.isBlank())
                ? employeeRepository.findAll()
                : employeeRepository.findByDepartmentIgnoreCase(department.trim());
        return employees.stream().map(this::toResponse).toList();
    }

    public EmployeeResponse getEmployeeById(String id) {
        return toResponse(findEmployee(id));
    }

    public EmployeeResponse updateEmployee(String id, EmployeeRequest request) {
        Employee employee = findEmployee(id);
        String email = normalizeEmail(request.getEmail());

        if (employeeRepository.existsByEmailAndIdNot(email, id)) {
            throw new DuplicateEmailException(
                    "That email is already used by another employee");
        }

        employee.setFirstName(request.getFirstName().trim());
        employee.setLastName(request.getLastName().trim());
        employee.setEmail(email);
        employee.setDepartment(request.getDepartment().trim());
        employee.setDesignation(request.getDesignation().trim());
        employee.setSalary(request.getSalary());
        employee.setMobileNumber(request.getMobileNumber());

        return toResponse(employeeRepository.save(employee));
    }

    public void deleteEmployee(String id) {
        Employee employee = findEmployee(id);
        employeeRepository.delete(employee);
    }

    private Employee findEmployee(String id) {
        return employeeRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Employee not found with id: " + id));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private EmployeeResponse toResponse(Employee employee) {
        return new EmployeeResponse(
                employee.getId(),
                employee.getFirstName(),
                employee.getLastName(),
                employee.getEmail(),
                employee.getDepartment(),
                employee.getDesignation(),
                employee.getSalary(),
                employee.getMobileNumber()
        );
    }
}