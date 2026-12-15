package com.codeatlas.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Request payload to connect a public GitHub repository.
 */
public record ConnectRepositoryRequest(
        @NotBlank(message = "GitHub repository URL is required")
        @Size(max = 500, message = "Repository URL is too long")
        String url
) {
    public ConnectRepositoryRequest {
        url = url == null ? null : url.trim();
    }
}
