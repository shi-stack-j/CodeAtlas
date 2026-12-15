package com.codeatlas.service;

import com.codeatlas.exception.BadRequestException;

import java.net.URI;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Strictly parses and validates public GitHub repository URLs, preventing SSRF or arbitrary URL fetches.
 */
public final class GitHubUrlParser {

    private static final Pattern SEGMENT_PATTERN = Pattern.compile("^[A-Za-z0-9](?:[A-Za-z0-9._-]{0,98}[A-Za-z0-9])?$");

    private GitHubUrlParser() {
    }

    public record GitHubRepoCoordinates(String owner, String repository) {
        public String fullName() {
            return owner + "/" + repository;
        }
    }

    public static GitHubRepoCoordinates parse(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw new BadRequestException("GitHub repository URL is required");
        }

        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid GitHub repository URL format");
        }

        String scheme = uri.getScheme();
        if (scheme == null || !"https".equalsIgnoreCase(scheme)) {
            throw new BadRequestException("Repository URL must use https://github.com");
        }

        String host = uri.getHost();
        if (host == null) {
            throw new BadRequestException("Repository URL must point to github.com");
        }
        String normalizedHost = host.toLowerCase(Locale.ROOT);
        if (!"github.com".equals(normalizedHost) && !"www.github.com".equals(normalizedHost)) {
            throw new BadRequestException("Only github.com repository URLs are supported");
        }

        if (uri.getPort() != -1 || uri.getRawUserInfo() != null) {
            throw new BadRequestException("Invalid GitHub repository URL");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw new BadRequestException("Repository URL must not contain query parameters or fragments");
        }

        String path = uri.getPath();
        if (path == null) {
            throw new BadRequestException("Repository URL must follow https://github.com/{owner}/{repository}");
        }

        String trimmedPath = path.replaceAll("^/+|/+$", "");
        String[] segments = trimmedPath.split("/");
        if (segments.length != 2) {
            throw new BadRequestException("Repository URL must follow https://github.com/{owner}/{repository}");
        }

        String owner = segments[0];
        String repo = segments[1].endsWith(".git")
                ? segments[1].substring(0, segments[1].length() - 4)
                : segments[1];

        if (!SEGMENT_PATTERN.matcher(owner).matches() || !SEGMENT_PATTERN.matcher(repo).matches()) {
            throw new BadRequestException("Invalid GitHub owner or repository name");
        }

        if ("..".equals(owner) || "..".equals(repo) || ".".equals(owner) || ".".equals(repo)) {
            throw new BadRequestException("Invalid GitHub owner or repository name");
        }

        return new GitHubRepoCoordinates(owner, repo);
    }
}
