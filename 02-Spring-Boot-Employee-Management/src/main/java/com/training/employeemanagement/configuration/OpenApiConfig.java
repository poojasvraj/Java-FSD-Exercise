package com.training.employeemanagement.configuration;

import io.swagger.v3.oas.annotations.OpenAPIDefinition;
import io.swagger.v3.oas.annotations.info.Info;
import org.springframework.context.annotation.Configuration;

@Configuration
@OpenAPIDefinition(info = @Info(
        title = "Employee Management API",
        version = "1.0",
        description = "Beginner Employee Management CRUD API"
))
public class OpenApiConfig {
}