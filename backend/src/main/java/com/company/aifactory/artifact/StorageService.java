package com.company.aifactory.artifact;

import com.company.aifactory.config.AppProperties;
import org.springframework.stereotype.Service;
import org.springframework.util.FileSystemUtils;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/** Local file storage for generated projects and uploaded documents. All paths are validated. */
@Service
public class StorageService {

    private final Path root;

    public StorageService(AppProperties properties) {
        this.root = Path.of(properties.storage().root()).toAbsolutePath().normalize();
        try {
            Files.createDirectories(root);
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot create storage root " + root, e);
        }
    }

    public Path root() {
        return root;
    }

    public Path projectDir(UUID projectId) {
        return root.resolve("projects").resolve(projectId.toString());
    }

    /** Directory holding generation version N of a project. */
    public Path codeVersionDir(UUID projectId, int version) {
        return projectDir(projectId).resolve("code").resolve("v" + version);
    }

    public Path documentsDir() {
        return root.resolve("documents");
    }

    /**
     * Rejects absolute paths, "..", backslashes, drive letters and control characters (section 9.4),
     * then checks the resolved path stays inside {@code base}.
     */
    public static Path safeResolve(Path base, String relativePath) {
        if (relativePath == null || relativePath.isBlank() || relativePath.length() > 400) {
            throw new IllegalArgumentException("Invalid file path");
        }
        if (relativePath.startsWith("/") || relativePath.contains("\\") || relativePath.contains("..")
                || relativePath.matches("^[A-Za-z]:.*") || relativePath.chars().anyMatch(c -> c < 32)) {
            throw new IllegalArgumentException("Unsafe file path: " + relativePath);
        }
        Path resolved = base.resolve(relativePath).normalize();
        if (!resolved.startsWith(base.normalize())) {
            throw new IllegalArgumentException("Path escapes the workspace: " + relativePath);
        }
        return resolved;
    }

    public Path write(Path base, String relativePath, String content) {
        Path target = safeResolve(base, relativePath);
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(target, content, StandardCharsets.UTF_8);
            return target;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public String read(Path file) {
        try {
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void copyTree(Path source, Path target) {
        try {
            FileSystemUtils.copyRecursively(source, target);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void deleteProjectFiles(UUID projectId) {
        try {
            FileSystemUtils.deleteRecursively(projectDir(projectId));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
