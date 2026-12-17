package com.codeatlas.service;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Enforces safe file-type filtering, secret exclusions, and storage/size limits during repository sync.
 */
public final class GitHubIngestionPolicy {

    public static final int MAX_FILES_PER_REPOSITORY = 300;
    public static final long MAX_FILE_SIZE_BYTES = 256L * 1024L; // 256 KB
    public static final long MAX_TOTAL_CONTENT_BYTES = 10L * 1024L * 1024L; // 10 MB

    private static final Set<String> EXCLUDED_DIRECTORIES = Set.of(
            ".git",
            ".github",
            "node_modules",
            "target",
            "build",
            "dist",
            "out",
            "vendor",
            ".gradle",
            ".mvn",
            ".idea",
            ".vscode",
            "__pycache__",
            "coverage",
            ".next",
            ".cache",
            "bin",
            "obj"
    );

    private static final Set<String> SENSITIVE_EXTENSIONS = Set.of(
            "pem", "key", "p12", "pfx", "jks", "keystore", "crt", "cer", "der", "env"
    );

    private static final Set<String> BINARY_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "gif", "webp", "ico", "bmp", "svg",
            "pdf", "zip", "tar", "gz", "jar", "war", "ear", "class",
            "exe", "dll", "so", "dylib", "woff", "woff2", "ttf", "eot",
            "mp3", "mp4", "mov", "avi", "lock"
    );

    private static final Map<String, String> EXTENSION_TO_LANGUAGE = Map.ofEntries(
            Map.entry("java", "Java"),
            Map.entry("kt", "Kotlin"),
            Map.entry("kts", "Kotlin"),
            Map.entry("groovy", "Groovy"),
            Map.entry("xml", "XML"),
            Map.entry("yml", "YAML"),
            Map.entry("yaml", "YAML"),
            Map.entry("properties", "Properties"),
            Map.entry("json", "JSON"),
            Map.entry("js", "JavaScript"),
            Map.entry("jsx", "JSX"),
            Map.entry("mjs", "JavaScript"),
            Map.entry("cjs", "JavaScript"),
            Map.entry("ts", "TypeScript"),
            Map.entry("tsx", "TSX"),
            Map.entry("html", "HTML"),
            Map.entry("css", "CSS"),
            Map.entry("scss", "SCSS"),
            Map.entry("md", "Markdown"),
            Map.entry("sql", "SQL"),
            Map.entry("sh", "Shell"),
            Map.entry("bash", "Shell"),
            Map.entry("py", "Python"),
            Map.entry("go", "Go"),
            Map.entry("rs", "Rust"),
            Map.entry("c", "C"),
            Map.entry("h", "C"),
            Map.entry("cpp", "C++"),
            Map.entry("hpp", "C++"),
            Map.entry("cs", "C#"),
            Map.entry("rb", "Ruby"),
            Map.entry("php", "PHP"),
            Map.entry("gradle", "Gradle"),
            Map.entry("toml", "TOML"),
            Map.entry("txt", "Text")
    );

    private static final Set<String> SUPPORTED_SPECIAL_FILENAMES = Set.of(
            "dockerfile", "makefile", "jenkinsfile", "readme", "procfile"
    );

    private static final Set<String> EXCLUDED_GENERATED_FILENAMES = Set.of(
            "package-lock.json",
            "npm-shrinkwrap.json",
            "pnpm-lock.yaml",
            "yarn.lock",
            "composer.lock",
            "cargo.lock",
            "poetry.lock",
            "pipfile.lock",
            "gemfile.lock"
    );

    private GitHubIngestionPolicy() {
    }

    public static boolean isPathEligible(String filePath, long reportedSizeBytes) {
        if (filePath == null || filePath.isBlank() || filePath.length() > 700) {
            return false;
        }
        if (reportedSizeBytes <= 0 || reportedSizeBytes > MAX_FILE_SIZE_BYTES) {
            return false;
        }

        String[] segments = filePath.split("/");
        for (int i = 0; i < segments.length - 1; i++) {
            if (EXCLUDED_DIRECTORIES.contains(segments[i].toLowerCase(Locale.ROOT))) {
                return false;
            }
        }

        String fileName = segments[segments.length - 1];
        if (isSensitiveFile(fileName, filePath)) {
            return false;
        }

        String lowerName = fileName.toLowerCase(Locale.ROOT);
        if (EXCLUDED_GENERATED_FILENAMES.contains(lowerName)) {
            return false;
        }
        if (SUPPORTED_SPECIAL_FILENAMES.contains(lowerName)) {
            return true;
        }

        String ext = extractExtension(fileName);
        if (ext == null || BINARY_EXTENSIONS.contains(ext) || SENSITIVE_EXTENSIONS.contains(ext)) {
            return false;
        }

        return EXTENSION_TO_LANGUAGE.containsKey(ext);
    }

    public static boolean isSensitiveFile(String fileName, String fullPath) {
        String lowerName = fileName.toLowerCase(Locale.ROOT);
        String lowerPath = fullPath.toLowerCase(Locale.ROOT);

        if (lowerName.equals(".env") || lowerName.startsWith(".env.")) {
            return true;
        }
        if (lowerName.contains("id_rsa") || lowerName.contains("id_ed25519") || lowerName.contains("id_ecdsa")) {
            return true;
        }
        if (lowerName.contains("secret") || lowerName.contains("credential") || lowerName.contains("private_key")) {
            return true;
        }
        if (lowerPath.endsWith(".pem") || lowerPath.endsWith(".key") || lowerPath.endsWith(".p12")) {
            return true;
        }
        return false;
    }

    public static String extractFileName(String filePath) {
        int idx = filePath.lastIndexOf('/');
        return idx >= 0 ? filePath.substring(idx + 1) : filePath;
    }

    public static String extractExtension(String fileName) {
        int idx = fileName.lastIndexOf('.');
        if (idx <= 0 || idx == fileName.length() - 1) {
            return null;
        }
        return fileName.substring(idx + 1).toLowerCase(Locale.ROOT);
    }

    public static String detectLanguage(String fileName, String extension) {
        String lowerName = fileName.toLowerCase(Locale.ROOT);
        if ("dockerfile".equals(lowerName)) return "Dockerfile";
        if ("makefile".equals(lowerName)) return "Makefile";
        if ("jenkinsfile".equals(lowerName)) return "Groovy";
        if (extension == null) return "Plain Text";
        return EXTENSION_TO_LANGUAGE.getOrDefault(extension, "Plain Text");
    }

    public static boolean isBinaryContent(String content) {
        if (content == null) {
            return true;
        }
        int checkLen = Math.min(content.length(), 4096);
        int controlChars = 0;
        for (int i = 0; i < checkLen; i++) {
            char c = content.charAt(i);
            if (c == '\0') {
                return true;
            }
            if (c < 0x09 || (c > 0x0D && c < 0x20)) {
                controlChars++;
            }
        }
        return checkLen > 0 && ((double) controlChars / checkLen) > 0.1;
    }
}
