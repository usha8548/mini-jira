package com.minijira.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateProjectRequest(
        @NotBlank(message = "keyCode is required")
        @Size(max = 16, message = "keyCode must not exceed 16 characters")
        @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_]{1,15}$", message = "keyCode must be alphanumeric starting with a letter")
        String keyCode,

        @NotBlank(message = "name is required")
        @Size(max = 140, message = "name must not exceed 140 characters")
        String name,

        String description
) {
}
