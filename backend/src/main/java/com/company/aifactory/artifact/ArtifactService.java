package com.company.aifactory.artifact;

import com.company.aifactory.shared.Hashing;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/** Writes generated files to versioned folders and registers each one with its hash. */
@Service
public class ArtifactService {

    public static final String ROOT = "generated-application";

    private final ArtifactRepository artifacts;
    private final StorageService storage;

    public ArtifactService(ArtifactRepository artifacts, StorageService storage) {
        this.artifacts = artifacts;
        this.storage = storage;
    }

    public int latestVersion(UUID projectId) {
        return artifacts.maxVersion(projectId);
    }

    public Path versionRoot(UUID projectId, int version) {
        return storage.codeVersionDir(projectId, version).resolve(ROOT);
    }

    /** Stores a complete new code version. Paths are validated before anything is written. */
    @Transactional
    public int storeNewVersion(UUID projectId, UUID executionId, List<GeneratedFile> files) {
        int version = latestVersion(projectId) + 1;
        Path base = versionRoot(projectId, version);
        Set<String> seen = new HashSet<>();
        for (GeneratedFile f : files) {
            StorageService.safeResolve(base, f.path());
            if (!seen.add(f.path())) throw new IllegalArgumentException("Duplicate generated path " + f.path());
        }
        for (GeneratedFile f : files) {
            register(projectId, executionId, version, base, f);
        }
        return version;
    }

    /** Copies version N to N+1, applies the given replacements/additions and registers every file. */
    @Transactional
    public int deriveVersion(UUID projectId, UUID executionId, int fromVersion, List<GeneratedFile> changes,
                             String producerForCopies) {
        Map<String, GeneratedFile> merged = new LinkedHashMap<>();
        for (Artifact a : artifacts.findByProjectIdAndVersionOrderByRelativePathAsc(projectId, fromVersion)) {
            merged.put(a.getRelativePath(), new GeneratedFile(a.getRelativePath(),
                    storage.read(Path.of(a.getStoragePath())), a.getArtifactType(), a.getProducer()));
        }
        for (GeneratedFile c : changes) merged.put(c.path(), c);
        return storeNewVersion(projectId, executionId, new ArrayList<>(merged.values()));
    }

    private void register(UUID projectId, UUID executionId, int version, Path base, GeneratedFile f) {
        Path written = storage.write(base, f.path(), f.content());
        byte[] bytes = f.content().getBytes(StandardCharsets.UTF_8);
        Artifact a = new Artifact();
        a.setProjectId(projectId);
        a.setExecutionId(executionId);
        a.setArtifactType(f.type());
        a.setName(Path.of(f.path()).getFileName().toString());
        a.setRelativePath(f.path());
        a.setVersion(version);
        a.setStoragePath(written.toString());
        a.setContentType(contentType(f.path()));
        a.setChecksum(Hashing.sha256(bytes));
        a.setSizeBytes(bytes.length);
        a.setProducer(f.producer());
        artifacts.save(a);
    }

    public List<Artifact> list(UUID projectId, int version) {
        return artifacts.findByProjectIdAndVersionOrderByRelativePathAsc(projectId, version);
    }

    /** Reads all files of a version as path -> content. */
    public Map<String, String> readAll(UUID projectId, int version) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Artifact a : list(projectId, version)) {
            out.put(a.getRelativePath(), storage.read(Path.of(a.getStoragePath())));
        }
        return out;
    }

    public String readContent(Artifact a) {
        return storage.read(Path.of(a.getStoragePath()));
    }

    /** Lists files physically present in a version folder (used for export). */
    public List<Path> filesOnDisk(UUID projectId, int version) {
        Path base = versionRoot(projectId, version);
        if (!Files.exists(base)) return List.of();
        try (Stream<Path> s = Files.walk(base)) {
            return s.filter(Files::isRegularFile).sorted().toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String contentType(String path) {
        String p = path.toLowerCase(Locale.ROOT);
        if (p.endsWith(".java")) return "text/x-java";
        if (p.endsWith(".ts")) return "text/typescript";
        if (p.endsWith(".html")) return "text/html";
        if (p.endsWith(".css") || p.endsWith(".scss")) return "text/css";
        if (p.endsWith(".json")) return "application/json";
        if (p.endsWith(".md")) return "text/markdown";
        if (p.endsWith(".sql")) return "application/sql";
        if (p.endsWith(".xml")) return "application/xml";
        if (p.endsWith(".yml") || p.endsWith(".yaml")) return "application/yaml";
        if (p.endsWith(".mmd")) return "text/vnd.mermaid";
        return "text/plain";
    }
}
