package com.codeatlas.entity;

/**
 * Supported AI documentation categories generated from connected repository analysis and files.
 */
public enum DocumentationCategory {
    PROJECT_OVERVIEW("Project Overview", "Purpose, detected languages, technology stack, and project structure"),
    ARCHITECTURE("Architecture Documentation", "Packages, layers, key classes, and structural dependencies"),
    API_DOCUMENTATION("API Documentation", "Spring REST controllers, HTTP endpoints, request DTOs, and responses"),
    DATABASE_DOCUMENTATION("Database Documentation", "JPA entities, fields, relationships, and repository persistence"),
    SETUP_GUIDE("Setup and Installation Guide", "Prerequisites, environment variables, database setup, and run commands"),
    ONBOARDING_GUIDE("Developer Onboarding Guide", "Codebase walkthrough, entry points, request flow, and reading order");

    private final String displayName;
    private final String description;

    DocumentationCategory(String displayName, String description) {
        this.displayName = displayName;
        this.description = description;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }
}
