package com.company.aifactory.agent.testing;

import com.company.aifactory.agent.code_generation.CodeGenerationAgent.GenerationPlan;
import com.company.aifactory.agent.common.*;
import com.company.aifactory.agent.database.DatabaseSpecification;
import com.company.aifactory.artifact.ArtifactService;
import com.company.aifactory.artifact.GeneratedFile;
import com.company.aifactory.artifact.StorageService;
import com.company.aifactory.execution.*;
import com.company.aifactory.execution.RunnerClient.RunResult;
import com.company.aifactory.project.Project;
import com.company.aifactory.shared.Json;
import com.company.aifactory.spec.DocKind;
import com.company.aifactory.spec.SpecDocument;
import com.company.aifactory.spec.SpecService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.*;

/** Agent 5: generates tests, then compiles and runs them in the isolated runner (section 4.7). */
@Component
public class TestingAgent implements Agent {

    private static final Logger log = LoggerFactory.getLogger(TestingAgent.class);
    private static final int MAX_LOG = 60_000;

    private final ArtifactService artifacts;
    private final SpecService specs;
    private final RunnerClient runner;
    private final TestResultRepository results;
    private final StorageService storage;

    public TestingAgent(ArtifactService artifacts, SpecService specs, RunnerClient runner,
                        TestResultRepository results, StorageService storage) {
        this.artifacts = artifacts;
        this.specs = specs;
        this.runner = runner;
        this.results = results;
        this.storage = storage;
    }

    @Override
    public AgentType type() {
        return AgentType.TESTING;
    }

    @Override
    public AgentOutcome run(AgentContext ctx) {
        Project p = ctx.project();
        int version = artifacts.latestVersion(p.getId());
        if (version == 0) throw new AgentException("No generated code to test: run the code generation first");
        Map<String, String> files = artifacts.readAll(p.getId(), version);
        List<String> warnings = new ArrayList<>();

        boolean hasBackendTests = files.keySet().stream().anyMatch(f -> f.startsWith("backend/src/test/java/"));
        int generatedTests = 0;
        if (!hasBackendTests) {
            String planJson = files.get("docs/generation-plan.json");
            if (planJson == null) throw new AgentException("Generation plan missing from code version v" + version);
            GenerationPlan plan = Json.read(planJson, GenerationPlan.class);
            SpecDocument design = specs.latestApproved(DocKind.DATABASE, p.getId())
                    .orElseThrow(() -> new AgentException("The data model must be approved"));
            DatabaseSpecification spec = Json.read(design.getStructuredContent(), DatabaseSpecification.class).normalized();
            List<GeneratedFile> tests = TestGenerator.generate(plan.basePackage(), spec);
            for (GeneratedFile t : tests) {
                List<String> problems = syntaxCheck(t);
                if (!problems.isEmpty()) throw new AgentException("Generated test is malformed: " + problems);
            }
            generatedTests = (int) tests.stream().filter(t -> t.path().endsWith(".java"))
                    .mapToInt(t -> TestGenerator.countTests(t.content())).sum();
            version = artifacts.deriveVersion(p.getId(), ctx.execution().getId(), version, tests, "TESTING");
            files = artifacts.readAll(p.getId(), version);
        }

        TestResult result = new TestResult();
        result.setProjectId(p.getId());
        result.setExecutionId(ctx.execution().getId());
        result.setCodeVersion(version);
        Map<String, Object> details = new LinkedHashMap<>();
        StringBuilder logs = new StringBuilder();

        if (!runner.enabled()) {
            fillError(result, "The isolated runner is disabled (RUNNER_ENABLED=false): tests were generated but not executed");
            warnings.add(result.getLogs());
        } else {
            try {
                RunResult java = runner.run("java", Zips.zip(files, "backend/"));
                result.setBackendCompiled(java.compiled());
                result.setDurationMs(java.durationMs());
                if (java.tests() != null) {
                    result.setTotalTests(java.tests().total());
                    result.setPassedTests(java.tests().passed());
                    result.setFailedTests(java.tests().failed());
                    result.setSkippedTests(java.tests().skipped());
                    details.put("cases", java.tests().cases());
                }
                details.put("coverage", java.coverage());
                details.put("backendStatus", java.status());
                logs.append("===== backend: mvn test (exit ").append(java.exitCode()).append(java.timedOut() ? ", TIMEOUT" : "")
                        .append(") =====\n").append(java.log() == null ? "" : java.log()).append("\n\n");

                RunResult node = runner.run("node", Zips.zip(files, "frontend/"));
                result.setFrontendBuilt(node.compiled());
                result.setDurationMs(result.getDurationMs() + node.durationMs());
                details.put("frontendStatus", node.status());
                logs.append("===== frontend: ng build + spec type-check (exit ").append(node.exitCode())
                        .append(node.timedOut() ? ", TIMEOUT" : "").append(") =====\n")
                        .append(node.log() == null ? "" : node.log());

                boolean ok = java.compiled() && result.getFailedTests() == 0 && result.getTotalTests() > 0 && node.compiled();
                result.setStatus(ok ? TestResult.Status.PASSED : TestResult.Status.FAILED);
                result.setLogs(truncate(logs.toString()));
                if (java.timedOut() || node.timedOut()) warnings.add("Execution reached the time limit");
            } catch (Exception e) {
                log.warn("Runner call failed: {}", e.getMessage());
                fillError(result, "The isolated runner could not be reached (" + e.getClass().getSimpleName()
                        + "). Check that the 'runner' service and the runner images are available.");
                warnings.add(result.getLogs());
            }
        }
        details.put("generatedTestMethods", generatedTests);
        result.setDetails(Json.write(details));
        results.save(result);
        writeReport(p, result);

        AgentOutcome outcome = new AgentOutcome(String.format("Tests on code v%d: %s — %d/%d passed, backend compiled: %s, frontend built: %s",
                version, result.getStatus(), result.getPassedTests(), result.getTotalTests(),
                result.isBackendCompiled(), result.getFrontendBuilt()))
                .put("codeVersion", version)
                .put("testResultId", result.getId())
                .put("testsPassed", result.getStatus() == TestResult.Status.PASSED)
                .put("runnerError", result.getStatus() == TestResult.Status.ERROR)
                .put("compiled", result.isBackendCompiled());
        warnings.forEach(outcome::warn);
        return outcome;
    }

    private static void fillError(TestResult result, String message) {
        result.setStatus(TestResult.Status.ERROR);
        result.setBackendCompiled(false);
        result.setLogs(message);
    }

    /** Cheap structural check before spending a container run. */
    static List<String> syntaxCheck(GeneratedFile f) {
        List<String> problems = new ArrayList<>();
        if (!f.path().endsWith(".java")) return problems;
        long open = f.content().chars().filter(c -> c == '{').count();
        long close = f.content().chars().filter(c -> c == '}').count();
        if (open != close) problems.add(f.path() + ": unbalanced braces");
        if (!f.content().contains("class ")) problems.add(f.path() + ": no class declaration");
        if (!f.content().startsWith("package ")) problems.add(f.path() + ": missing package");
        return problems;
    }

    private void writeReport(Project p, TestResult r) {
        String md = "# Test report — " + p.getName() + "\n\n"
                + "| Item | Value |\n|---|---|\n"
                + "| Code version | v" + r.getCodeVersion() + " |\n| Status | " + r.getStatus() + " |\n"
                + "| Backend compiled | " + r.isBackendCompiled() + " |\n| Frontend built | " + r.getFrontendBuilt() + " |\n"
                + "| Tests | " + r.getPassedTests() + " passed / " + r.getFailedTests() + " failed / " + r.getSkippedTests()
                + " skipped / " + r.getTotalTests() + " total |\n| Duration | " + r.getDurationMs() + " ms |\n\n"
                + "## Details\n\n```json\n" + r.getDetails() + "\n```\n\n## Logs (truncated)\n\n```text\n"
                + (r.getLogs() == null ? "" : r.getLogs().length() > 20000 ? r.getLogs().substring(r.getLogs().length() - 20000) : r.getLogs())
                + "\n```\n";
        Path dir = storage.projectDir(p.getId()).resolve("reports");
        Path file = storage.write(dir, "test-report-v" + r.getCodeVersion() + ".md", md);
        r.setReportPath(file.toString());
        results.save(r);
    }

    private static String truncate(String s) {
        return s.length() <= MAX_LOG ? s : "[...truncated...]\n" + s.substring(s.length() - MAX_LOG);
    }
}
