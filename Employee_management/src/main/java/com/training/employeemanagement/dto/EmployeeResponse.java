package com.training.employeemanagement.dto;

public record EmployeeResponse(
        String id,
        String firstName,
        String lastName,
        String email,
        String department,
        String designation,
        double salary,
        String mobileNumber
) {
}