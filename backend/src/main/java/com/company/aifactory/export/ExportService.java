package com.company.aifactory.export;

import com.company.aifactory.artifact.ArtifactService;
import com.company.aifactory.artifact.StorageService;
import com.company.aifactory.exception.ApiException;
import com.company.aifactory.project.Project;
import com.company.aifactory.spec.DocKind;
import com.company.aifactory.spec.SpecService;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Builds the downloadable archive (section 9.6): generated project + latest documents and reports. */
@Service
public class ExportService {

    private final ArtifactService artifacts;
    private final StorageService storage;
    private final SpecService specs;

    public ExportService(ArtifactService artifacts, StorageService storage, SpecService specs) {
        this.artifacts = artifacts;
        this.storage = storage;
        this.specs = specs;
    }

    public void writeZip(Project project, Integer requestedVersion, OutputStream out) {
        int version = requestedVersion == null ? artifacts.latestVersion(project.getId()) : requestedVersion;
        if (version == 0) throw ApiException.conflict("No generated code to export yet");
        Path base = artifacts.versionRoot(project.getId(), version);
        if (!Files.isDirectory(base)) throw ApiException.notFound("Code version v" + version);
        String root = ArtifactService.ROOT + "/";
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            for (Path file : artifacts.filesOnDisk(project.getId(), version)) {
                String rel = base.relativize(file).toString().replace('\\', '/');
                zip.putNextEntry(new ZipEntry(root + rel));
                Files.copy(file, zip);
                zip.closeEntry();
            }
            Path reports = storage.projectDir(project.getId()).resolve("reports");
            addIfExists(zip, reports.resolve("test-report-v" + version + ".md"), root + "docs/test-report.md");
            addIfExists(zip, reports.resolve("review-report-v" + version + ".md"), root + "docs/review-report.md");
            // Latest approved specifications, in case they changed after generation.
            specs.latestApproved(DocKind.REQUIREMENTS, project.getId())
                    .ifPresent(d -> addText(zip, root + "docs/specifications-latest.md", d.getContent()));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void addIfExists(ZipOutputStream zip, Path file, String name) throws IOException {
        if (!Files.exists(file)) return;
        zip.putNextEntry(new ZipEntry(name));
        Files.copy(file, zip);
        zip.closeEntry();
    }

    private static void addText(ZipOutputStream zip, String name, String content) {
        try {
            zip.putNextEntry(new ZipEntry(name));
            zip.write((content == null ? "" : content).getBytes(java.nio.charset.StandardCharsets.UTF_8));
            zip.closeEntry();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
