package com.company.aifactory.agent.review;

import com.company.aifactory.agent.architecture.ArchitectureSpecification;
import com.company.aifactory.agent.common.*;
import com.company.aifactory.agent.database.DatabaseSpecValidator;
import com.company.aifactory.agent.database.DatabaseSpecification;
import com.company.aifactory.agent.database.Naming;
import com.company.aifactory.agent.requirements.RequirementsSpecification;
import com.company.aifactory.artifact.ArtifactService;
import com.company.aifactory.artifact.StorageService;
import com.company.aifactory.execution.AiServiceClient;
import com.company.aifactory.execution.TestResult;
import com.company.aifactory.execution.TestResultRepository;
import com.company.aifactory.llm.LlmModels.Structured;
import com.company.aifactory.llm.StructuredOutputService;
import com.company.aifactory.project.Project;
import com.company.aifactory.review.ReviewReport;
import com.company.aifactory.review.ReviewReport.Decision;
import com.company.aifactory.review.ReviewReportRepository;
import com.company.aifactory.shared.Json;
import com.company.aifactory.spec.DocKind;
import com.company.aifactory.spec.SpecDocument;
import com.company.aifactory.spec.SpecService;
import org.springframework.stereotype.Component;

import java.text.Normalizer;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Agent 6: checks coherence and quality of every deliverable (section 4.8). The decision is computed from
 * deterministic checks (compilation, tests, contracts, static analysis); the LLM only writes the summary.
 */
@Component
public class ReviewAgent implements Agent {

    public enum Severity { CRITICAL, MAJOR, WARNING, INFO }

    public record Finding(Severity severity, String category, String message, String file, String recommendation,
                          boolean correctable) {}

    public record LlmReview(String summary, List<String> suggestions) {
        List<String> validate() {
            return summary == null || summary.isBlank() ? List.of("summary is required") : List.of();
        }
    }

    private static final Pattern SECRET = Pattern.compile(
            "(?i)(password|secret|api[_-]?key|token)\\s*[:=]\\s*\"[^\"$]{6,}\"|AKIA[0-9A-Z]{16}|sk-[A-Za-z0-9]{20,}");

    private final SpecService specs;
    private final ArtifactService artifacts;
    private final TestResultRepository testResults;
    private final ReviewReportRepository reports;
    private final AiServiceClient aiService;
    private final StructuredOutputService structured;
    private final StorageService storage;

    public ReviewAgent(SpecService specs, ArtifactService artifacts, TestResultRepository testResults,
                       ReviewReportRepository reports, AiServiceClient aiService, StructuredOutputService structured,
                       StorageService storage) {
        this.specs = specs;
        this.artifacts = artifacts;
        this.testResults = testResults;
        this.reports = reports;
        this.aiService = aiService;
        this.structured = structured;
        this.storage = storage;
    }

    @Override
    public AgentType type() {
        return AgentType.REVIEW;
    }

    @Override
    public AgentOutcome run(AgentContext ctx) {
        Project p = ctx.project();
        int version = artifacts.latestVersion(p.getId());
        if (version == 0) throw new AgentException("Nothing to review: no generated code");
        Map<String, String> files = artifacts.readAll(p.getId(), version);
        List<Finding> findings = new ArrayList<>();
        List<String> conforming = new ArrayList<>();

        RequirementsSpecification req = specs.latestApproved(DocKind.REQUIREMENTS, p.getId())
                .map(d -> Json.read(d.getStructuredContent(), RequirementsSpecification.class)).orElse(null);
        ArchitectureSpecification arch = specs.latestApproved(DocKind.ARCHITECTURE, p.getId())
                .map(d -> Json.read(d.getStructuredContent(), ArchitectureSpecification.class)).orElse(null);
        SpecDocument designDoc = specs.latestApproved(DocKind.DATABASE, p.getId())
                .orElseThrow(() -> new AgentException("The data model must be approved"));
        DatabaseSpecification db = Json.read(designDoc.getStructuredContent(), DatabaseSpecification.class).normalized();

        checkTests(p, version, findings, conforming);
        checkDataModel(db, findings, conforming);
        checkArchitecture(arch, db, findings, conforming);
        Map<String, Object> coverage = checkRequirementCoverage(req, db, findings, conforming);
        checkContracts(db, files, findings, conforming);
        checkStatic(files, findings, conforming, ctx);

        int critical = count(findings, Severity.CRITICAL);
        int major = count(findings, Severity.MAJOR);
        int warnings = count(findings, Severity.WARNING);
        boolean correctable = findings.stream().anyMatch(f -> f.correctable() && f.severity() != Severity.WARNING);
        Decision decision;
        if (critical > 0) decision = correctable ? Decision.NEEDS_REVISION : Decision.REJECTED;
        else if (major > 0) decision = Decision.NEEDS_REVISION;
        else if (warnings > 0) decision = Decision.APPROVED_WITH_WARNINGS;
        else decision = Decision.APPROVED;

        AgentOutcome outcome = new AgentOutcome("Review of code v" + version + ": " + decision + " (" + critical
                + " critical, " + major + " major, " + warnings + " warnings)");
        String summary = "Deterministic review: " + critical + " critical, " + major + " major, " + warnings + " warning(s).";
        List<String> suggestions = new ArrayList<>();
        try {
            Map<String, Object> input = new LinkedHashMap<>();
            input.put("decision", decision);
            input.put("findings", findings.stream().limit(40).toList());
            input.put("requirementCoverage", coverage);
            Structured<LlmReview> llm = structured.generate(type(), "review",
                    Map.of("projectName", p.getName(), "findings", Json.pretty(input), "language", p.getLanguage()),
                    LlmReview.class, LlmReview::validate, ctx.execution().getId());
            summary = llm.value().summary();
            if (llm.value().suggestions() != null) suggestions.addAll(llm.value().suggestions());
            outcome.llm(llm.tokensInput(), llm.tokensOutput(), llm.model(), llm.promptVersion());
        } catch (RuntimeException e) {
            outcome.warn("LLM summary unavailable (" + e.getMessage() + "); the deterministic report is complete");
        }

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("summary", summary);
        report.put("decision", decision);
        report.put("codeVersion", version);
        report.put("conforming", conforming);
        report.put("findings", findings);
        report.put("requirementCoverage", coverage);
        report.put("suggestions", suggestions);
        report.put("note", "The decision is based on compilation, tests and deterministic checks, not on the LLM opinion.");

        ReviewReport r = new ReviewReport();
        r.setProjectId(p.getId());
        r.setExecutionId(ctx.execution().getId());
        r.setCodeVersion(version);
        r.setDecision(decision);
        r.setSummary(summary);
        r.setReportContent(Json.pretty(report));
        r.setCriticalCount(critical);
        r.setMajorCount(major);
        r.setWarningCount(warnings);
        reports.save(r);
        storage.write(storage.projectDir(p.getId()).resolve("reports"), "review-report-v" + version + ".md",
                toMarkdown(p, r, findings, conforming, suggestions));

        return outcome.put("decision", decision.name())
                .put("correctable", correctable)
                .put("reviewReportId", r.getId())
                .put("codeVersion", version);
    }

    private void checkTests(Project p, int version, List<Finding> findings, List<String> conforming) {
        Optional<TestResult> latest = testResults.findFirstByProjectIdOrderByCreatedAtDesc(p.getId())
                .filter(t -> t.getCodeVersion() == version);
        if (latest.isEmpty()) {
            findings.add(new Finding(Severity.MAJOR, "tests", "No test execution for code v" + version, null,
                    "Run the Testing Agent", false));
            return;
        }
        TestResult t = latest.get();
        if (t.getStatus() == TestResult.Status.ERROR) {
            findings.add(new Finding(Severity.MAJOR, "tests", "Tests could not be executed: " + t.getLogs(), null,
                    "Start the runner service and build the runner images, then re-run the tests", false));
            return;
        }
        if (!t.isBackendCompiled()) {
            findings.add(new Finding(Severity.CRITICAL, "compilation", "The backend does not compile", firstFile(t.getLogs()),
                    "Fix the compilation errors shown in the test logs", true));
        } else {
            conforming.add("Backend compiles");
        }
        if (t.getFailedTests() > 0) {
            findings.add(new Finding(Severity.MAJOR, "tests", t.getFailedTests() + " test(s) failed out of " + t.getTotalTests(),
                    firstFile(t.getLogs()), "Analyse the failing tests; never delete tests to make the suite pass", true));
        } else if (t.isBackendCompiled() && t.getTotalTests() > 0) {
            conforming.add("All " + t.getTotalTests() + " backend tests pass");
        }
        if (Boolean.FALSE.equals(t.getFrontendBuilt())) {
            findings.add(new Finding(Severity.MAJOR, "compilation", "The Angular frontend does not build", null,
                    "Fix the TypeScript/template errors shown in the logs", true));
        } else if (Boolean.TRUE.equals(t.getFrontendBuilt())) {
            conforming.add("Angular frontend builds and test specs type-check");
        }
        try {
            Map<?, ?> details = Json.read(t.getDetails(), Map.class);
            if (details.get("coverage") instanceof Map<?, ?> cov && cov.get("line") instanceof Number line) {
                double pct = line.doubleValue() * 100;
                if (pct < 50) {
                    findings.add(new Finding(Severity.WARNING, "tests", String.format("Line coverage is low (%.1f%%)", pct), null,
                            "Add tests for service branches", false));
                } else {
                    conforming.add(String.format("Line coverage %.1f%%", pct));
                }
            }
        } catch (RuntimeException ignored) {
            // details without coverage
        }
    }

    private void checkDataModel(DatabaseSpecification db, List<Finding> findings, List<String> conforming) {
        List<String> errors = DatabaseSpecValidator.validate(db);
        errors.forEach(e -> findings.add(new Finding(Severity.CRITICAL, "data-model", e, "database/V1__init.sql",
                "Correct the data model and regenerate", false)));
        if (errors.isEmpty()) conforming.add("Data model is consistent (" + db.safeEntities().size() + " entities, valid relations)");
    }

    private void checkArchitecture(ArchitectureSpecification arch, DatabaseSpecification db, List<Finding> findings,
                                   List<String> conforming) {
        if (arch == null) return;
        Set<String> declared = new HashSet<>();
        arch.modules().forEach(m -> { if (m.entities() != null) m.entities().forEach(e -> declared.add(Naming.pascal(e))); });
        List<String> missing = db.safeEntities().stream().map(DatabaseSpecification.Entity::name)
                .filter(n -> !declared.contains(n)).toList();
        if (missing.isEmpty()) conforming.add("Every entity belongs to an architecture module");
        else findings.add(new Finding(Severity.WARNING, "architecture",
                "Entities not assigned to an architecture module: " + String.join(", ", missing), "docs/architecture.md",
                "Update the architecture so each entity has an owning module", false));
    }

    private Map<String, Object> checkRequirementCoverage(RequirementsSpecification req, DatabaseSpecification db,
                                                         List<Finding> findings, List<String> conforming) {
        Map<String, Object> coverage = new LinkedHashMap<>();
        if (req == null || req.functionalRequirements() == null) return coverage;
        Set<String> tokens = new HashSet<>();
        for (DatabaseSpecification.Entity e : db.safeEntities()) {
            for (String w : Naming.snake(e.name()).split("_")) if (w.length() > 3) tokens.add(w);
            if (e.description() != null) {
                for (String w : normalize(e.description()).split("[^a-z]+")) if (w.length() > 4) tokens.add(w);
            }
        }
        List<String> covered = new ArrayList<>();
        List<String> uncovered = new ArrayList<>();
        for (RequirementsSpecification.FunctionalRequirement fr : req.functionalRequirements()) {
            String text = normalize(fr.title() + " " + fr.description());
            boolean ok = tokens.stream().anyMatch(t -> text.contains(t) || text.contains(t.substring(0, Math.min(5, t.length()))));
            (ok ? covered : uncovered).add(fr.id());
        }
        coverage.put("covered", covered);
        coverage.put("notCovered", uncovered);
        coverage.put("ratio", req.functionalRequirements().isEmpty() ? 1.0
                : Math.round(100.0 * covered.size() / req.functionalRequirements().size()) / 100.0);
        if (!uncovered.isEmpty()) {
            findings.add(new Finding(Severity.WARNING, "requirements",
                    "Requirements without a matching generated resource: " + String.join(", ", uncovered),
                    "docs/specifications.md", "Implement these business rules manually or extend the data model", false));
        } else {
            conforming.add("Every functional requirement maps to a generated resource");
        }
        return coverage;
    }

    private static final Pattern RECORD = Pattern.compile("record\\s+\\w+Response\\(([^)]*)\\)", Pattern.DOTALL);
    private static final Pattern INTERFACE = Pattern.compile("export interface (\\w+) \\{([^}]*)}", Pattern.DOTALL);

    /** Frontend/backend contract checks (G.4): routes, property names, required fields. */
    private void checkContracts(DatabaseSpecification db, Map<String, String> files, List<Finding> findings,
                                List<String> conforming) {
        int problems = 0;
        for (DatabaseSpecification.Entity e : db.safeEntities()) {
            String route = Naming.kebab(Naming.plural(e.name()));
            Optional<Map.Entry<String, String>> controller = find(files, "/" + e.name() + "Controller.java");
            Optional<Map.Entry<String, String>> response = find(files, "/" + e.name() + "Response.java");
            Optional<Map.Entry<String, String>> model = find(files, "/" + Naming.kebab(e.name()) + ".model.ts");
            Optional<Map.Entry<String, String>> service = find(files, "/" + Naming.kebab(e.name()) + ".service.ts");
            if (controller.isEmpty() || response.isEmpty() || model.isEmpty() || service.isEmpty()) {
                findings.add(new Finding(Severity.CRITICAL, "api-contract", "Missing generated files for " + e.name(), null,
                        "Regenerate the code", false));
                problems++;
                continue;
            }
            if (!controller.get().getValue().contains("@RequestMapping(\"/api/" + route + "\")")
                    || !service.get().getValue().contains("/" + route + "`")) {
                findings.add(new Finding(Severity.CRITICAL, "api-contract", "Route mismatch for " + e.name(),
                        service.get().getKey(), "Align the Angular service URL with the controller mapping", false));
                problems++;
            }
            Set<String> backend = new TreeSet<>();
            Matcher m = RECORD.matcher(response.get().getValue());
            if (m.find()) {
                for (String component : m.group(1).split(",")) {
                    String[] parts = component.trim().split("\\s+");
                    if (parts.length >= 2) backend.add(parts[parts.length - 1]);
                }
            }
            Set<String> frontend = new TreeSet<>();
            Matcher i = INTERFACE.matcher(model.get().getValue());
            while (i.find()) {
                if (!i.group(1).equals(e.name())) continue;
                for (String line : i.group(2).split(";")) {
                    String l = line.trim();
                    if (l.contains(":")) frontend.add(l.substring(0, l.indexOf(':')).trim());
                }
            }
            if (!backend.equals(frontend)) {
                findings.add(new Finding(Severity.CRITICAL, "api-contract", "Property mismatch for " + e.name()
                        + ": backend " + backend + " vs frontend " + frontend, model.get().getKey(),
                        "Regenerate the TypeScript model from the backend DTO", false));
                problems++;
            }
        }
        if (problems == 0) conforming.add("Frontend models and services match the REST contracts (routes and properties)");
    }

    private void checkStatic(Map<String, String> files, List<Finding> findings, List<String> conforming, AgentContext ctx) {
        try {
            Map<String, String> sources = new LinkedHashMap<>();
            files.forEach((k, v) -> { if (k.endsWith(".java") || k.endsWith(".ts") || k.endsWith(".yml") || k.endsWith(".xml")) sources.put(k, v); });
            AiServiceClient.AnalysisResult analysis = aiService.analyzeCode(sources);
            int before = findings.size();
            for (AiServiceClient.Finding f : analysis.findings()) {
                Severity s = switch (f.severity() == null ? "INFO" : f.severity().toUpperCase(Locale.ROOT)) {
                    case "CRITICAL" -> Severity.CRITICAL;
                    case "MAJOR" -> Severity.MAJOR;
                    case "WARNING" -> Severity.WARNING;
                    default -> Severity.INFO;
                };
                findings.add(new Finding(s, "static-analysis:" + f.rule(), f.message(),
                        f.path() == null ? null : f.path() + (f.line() == null ? "" : ":" + f.line()), null, false));
            }
            if (findings.size() == before) conforming.add("Static analysis found no issue");
        } catch (RuntimeException e) {
            findings.add(new Finding(Severity.WARNING, "static-analysis",
                    "Python analysis service unreachable; local secret scan used instead", null, null, false));
            files.forEach((path, content) -> {
                if (SECRET.matcher(content).find()) {
                    findings.add(new Finding(Severity.CRITICAL, "security", "Possible hard-coded secret", path,
                            "Move secrets to environment variables", false));
                }
            });
        }
    }

    private static Optional<Map.Entry<String, String>> find(Map<String, String> files, String suffix) {
        return files.entrySet().stream().filter(e -> e.getKey().endsWith(suffix)).findFirst();
    }

    private static int count(List<Finding> findings, Severity s) {
        return (int) findings.stream().filter(f -> f.severity() == s).count();
    }

    private static String normalize(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    static String firstFile(String log) {
        if (log == null) return null;
        Matcher m = Pattern.compile("(src/(?:main|test)/java/[\\w/]+\\.java)").matcher(log);
        return m.find() ? "backend/" + m.group(1) : null;
    }

    private static String toMarkdown(Project p, ReviewReport r, List<Finding> findings, List<String> conforming,
                                     List<String> suggestions) {
        StringBuilder md = new StringBuilder("# Review report — ").append(p.getName()).append("\n\n");
        md.append("**Decision:** ").append(r.getDecision()).append("  \n**Code version:** v").append(r.getCodeVersion())
                .append("\n\n## Summary\n\n").append(r.getSummary()).append("\n\n## Conforming points\n\n");
        conforming.forEach(c -> md.append("- ").append(c).append('\n'));
        for (Severity s : Severity.values()) {
            List<Finding> list = findings.stream().filter(f -> f.severity() == s).toList();
            if (list.isEmpty()) continue;
            md.append("\n## ").append(s).append("\n\n");
            list.forEach(f -> md.append("- **[").append(f.category()).append("]** ").append(f.message())
                    .append(f.file() == null ? "" : " — `" + f.file() + "`")
                    .append(f.recommendation() == null ? "" : "  \n  _Recommendation:_ " + f.recommendation()).append('\n'));
        }
        md.append("\n## Suggestions\n\n");
        suggestions.forEach(s -> md.append("- ").append(s).append('\n'));
        md.append("\n_The decision relies on compilation, tests and deterministic checks; the LLM only summarises._\n");
        return md.toString();
    }
}
