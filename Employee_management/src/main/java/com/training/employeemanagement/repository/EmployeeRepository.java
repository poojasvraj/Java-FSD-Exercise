package com.training.employeemanagement.repository;

import com.training.employeemanagement.model.Employee;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface EmployeeRepository extends MongoRepository<Employee, String> {

    boolean existsByEmail(String email);

    boolean existsByEmailAndIdNot(String email, String id);

    List<Employee> findByDepartmentIgnoreCase(String department);
}
