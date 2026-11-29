package com.smartbus.server.identity.api.dto;

import com.smartbus.common.domain.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @NotBlank @Email @Size(max = 320) String email,
        @NotBlank @Size(min = 10, max = 100) String password,
        @NotBlank @Size(max = 150) String fullName,
        @Size(max = 20) String phone,
        Role role,
        @Size(max = 200) String companyName,
        @Size(max = 80) String registrationNumber) {
}
