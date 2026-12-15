package com.codeatlas.service;

import com.codeatlas.exception.BadRequestException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GitHubUrlParserTest {

    @Test
    void parsesValidPublicGitHubUrls() {
        var coords1 = GitHubUrlParser.parse("https://github.com/spring-projects/spring-petclinic");
        assertThat(coords1.owner()).isEqualTo("spring-projects");
        assertThat(coords1.repository()).isEqualTo("spring-petclinic");

        var coords2 = GitHubUrlParser.parse("https://www.github.com/acme/order-service.git/");
        assertThat(coords2.owner()).isEqualTo("acme");
        assertThat(coords2.repository()).isEqualTo("order-service");
    }

    @Test
    void rejectsNonGitHubAndInsecureUrls() {
        assertThatThrownBy(() -> GitHubUrlParser.parse("http://github.com/spring-projects/spring-petclinic"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> GitHubUrlParser.parse("https://gitlab.com/org/repo"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> GitHubUrlParser.parse("https://127.0.0.1/org/repo"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void rejectsInvalidGitHubPathsAndQueries() {
        assertThatThrownBy(() -> GitHubUrlParser.parse("https://github.com/only-owner"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> GitHubUrlParser.parse("https://github.com/owner/repo/tree/main"))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> GitHubUrlParser.parse("https://github.com/owner/repo?tab=readme"))
                .isInstanceOf(BadRequestException.class);
    }

    @Test
    void ingestionPolicyFiltersExcludedDirectoriesSecretsAndBinaryContent() {
        assertThat(GitHubIngestionPolicy.isPathEligible("src/main/java/App.java", 1024)).isTrue();
        assertThat(GitHubIngestionPolicy.isPathEligible("Dockerfile", 512)).isTrue();

        assertThat(GitHubIngestionPolicy.isPathEligible("node_modules/react/index.js", 500)).isFalse();
        assertThat(GitHubIngestionPolicy.isPathEligible("target/classes/App.class", 500)).isFalse();
        assertThat(GitHubIngestionPolicy.isPathEligible("dist/bundle.js", 500)).isFalse();
        assertThat(GitHubIngestionPolicy.isPathEligible("vendor/lib.php", 500)).isFalse();
        assertThat(GitHubIngestionPolicy.isPathEligible(".git/config", 500)).isFalse();

        assertThat(GitHubIngestionPolicy.isPathEligible(".env", 128)).isFalse();
        assertThat(GitHubIngestionPolicy.isPathEligible(".env.production", 128)).isFalse();
        assertThat(GitHubIngestionPolicy.isPathEligible("certs/server.pem", 512)).isFalse();
        assertThat(GitHubIngestionPolicy.isPathEligible("config/aws_credentials.json", 512)).isFalse();
        assertThat(GitHubIngestionPolicy.isPathEligible("assets/logo.png", 512)).isFalse();

        assertThat(GitHubIngestionPolicy.isPathEligible(
                "src/BigFile.java",
                GitHubIngestionPolicy.MAX_FILE_SIZE_BYTES + 1
        )).isFalse();

        assertThat(GitHubIngestionPolicy.isBinaryContent("abc\0def")).isTrue();
        assertThat(GitHubIngestionPolicy.isBinaryContent("public class Demo {}")).isFalse();
    }
}
