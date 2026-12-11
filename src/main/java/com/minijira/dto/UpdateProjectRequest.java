package com.minijira.dto;

import jakarta.validation.constraints.Size;

public record UpdateProjectRequest(
        @Size(max = 140, message = "name must not exceed 140 characters")
        String name,

        String description
) {
}
