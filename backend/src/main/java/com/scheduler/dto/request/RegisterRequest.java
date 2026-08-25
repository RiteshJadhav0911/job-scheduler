package com.scheduler.dto.request;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank String organizationName,
        @NotBlank String fullName,
        @Email @NotBlank String email,
        @Size(min = 8) String password
) {}
