package com.company.aifactory.agent.correction;

import com.company.aifactory.agent.common.*;
import com.company.aifactory.agent.testing.TestGenerator;
import com.company.aifactory.artifact.Artifact;
import com.company.aifactory.artifact.ArtifactService;
import com.company.aifactory.artifact.GeneratedFile;
import com.company.aifactory.execution.TestResult;
import com.company.aifactory.execution.TestResultRepository;
import com.company.aifactory.llm.LlmModels.Structured;
import com.company.aifactory.llm.StructuredOutputService;
import com.company.aifactory.project.Project;
import org.springframework.stereotype.Component;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bounded automatic correction (module J): one file per attempt, applied to a NEW code version so the
 * previous one stays intact; guarded against test deletion and configuration/security changes.
 */
@Component
public class CorrectionAgent implements Agent {

    public record Proposal(String path, String content, String explanation) {
        List<String> validate() {
            return explanation == null ? List.of("explanation is required") : List.of();
        }
    }

    private static final Pattern JAVA_PATH = Pattern.compile("(src/(?:main|test)/java/[\\w/]+\\.java)");
    private static final int MAX_LOG = 12_000;

    private final ArtifactService artifacts;
    private final TestResultRepository testResults;
    private final StructuredOutputService structured;

    public CorrectionAgent(ArtifactService artifacts, TestResultRepository testResults, StructuredOutputService structured) {
        this.artifacts = artifacts;
        this.testResults = testResults;
        this.structured = structured;
    }

    @Override
    public AgentType type() {
        return AgentType.CORRECTION;
    }

    @Override
    public AgentOutcome run(AgentContext ctx) {
        Project p = ctx.project();
        int version = artifacts.latestVersion(p.getId());
        TestResult failing = testResults.findFirstByProjectIdOrderByCreatedAtDesc(p.getId())
                .filter(t -> t.getCodeVersion() == version && t.getStatus() == TestResult.Status.FAILED)
                .orElseThrow(() -> new AgentException("No failing test result to correct for code v" + version));
        Map<String, String> files = artifacts.readAll(p.getId(), version);
        String log = failing.getLogs() == null ? "" : failing.getLogs();

        String suspect = suspectFile(log, files);
        if (suspect == null) {
            return new AgentOutcome("No source file could be identified from the failure log; no correction applied")
                    .put("applied", false);
        }
        List<String> allowed = files.keySet().stream()
                .filter(f -> f.startsWith("backend/src/") && f.endsWith(".java")).sorted().toList();
        String shownLog = log.length() > MAX_LOG ? log.substring(log.length() - MAX_LOG) : log;
        Structured<Proposal> result = structured.generate(type(), "correction",
                Map.of("files", String.join("\n", allowed), "log", shownLog, "suspectPath", suspect,
                        "suspectContent", files.get(suspect)),
                Proposal.class, Proposal::validate, ctx.execution().getId());
        Proposal proposal = result.value();
        List<String> rejected = check(proposal, files);
        if (!rejected.isEmpty()) {
            return new AgentOutcome("Correction rejected by the safety checks: " + String.join("; ", rejected))
                    .llm(result.tokensInput(), result.tokensOutput(), result.model(), result.promptVersion())
                    .put("applied", false).put("explanation", proposal.explanation());
        }
        String old = files.get(proposal.path());
        Artifact.Type type = proposal.path().contains("/src/test/") ? Artifact.Type.TEST : Artifact.Type.SOURCE;
        int newVersion = artifacts.deriveVersion(p.getId(), ctx.execution().getId(), version,
                List.of(new GeneratedFile(proposal.path(), proposal.content(), type, "CORRECTION")), "CORRECTION");
        return new AgentOutcome("Correction applied to " + proposal.path() + " in new code version v" + newVersion
                + " (" + diffSummary(old, proposal.content()) + "): " + proposal.explanation())
                .llm(result.tokensInput(), result.tokensOutput(), result.model(), result.promptVersion())
                .put("applied", true)
                .put("previousVersion", version)
                .put("codeVersion", newVersion)
                .put("file", proposal.path());
    }

    static String suspectFile(String log, Map<String, String> files) {
        Matcher m = JAVA_PATH.matcher(log);
        while (m.find()) {
            String path = "backend/" + m.group(1);
            if (files.containsKey(path)) return path;
        }
        // Surefire failures name the test class: map it back to its file.
        Matcher t = Pattern.compile("([A-Z]\\w+Test)").matcher(log);
        while (t.find()) {
            String name = "/" + t.group(1) + ".java";
            Optional<String> f = files.keySet().stream().filter(k -> k.endsWith(name)).findFirst();
            if (f.isPresent()) return f.get();
        }
        return null;
    }

    /** Guardrails of J.3. */
    public static List<String> check(Proposal proposal, Map<String, String> files) {
        List<String> problems = new ArrayList<>();
        if (proposal.path() == null || proposal.path().isBlank()) {
            problems.add("the model did not identify a safe fix");
            return problems;
        }
        String old = files.get(proposal.path());
        if (old == null) problems.add("unknown file " + proposal.path());
        if (!proposal.path().startsWith("backend/src/") || !proposal.path().endsWith(".java")) {
            problems.add("only existing Java sources may be corrected (no pom.xml, configuration or security files)");
        }
        if (proposal.content() == null || proposal.content().isBlank() || !proposal.content().trim().startsWith("package ")) {
            problems.add("the proposed content is not a complete Java file");
        } else if (proposal.content().length() > 100_000) {
            problems.add("the proposed content is too large");
        }
        if (old != null && proposal.content() != null) {
            if (old.equals(proposal.content())) problems.add("the proposal does not change anything");
            if (proposal.path().contains("/src/test/")
                    && TestGenerator.countTests(proposal.content()) < TestGenerator.countTests(old)) {
                problems.add("deleting tests to make the suite pass is forbidden");
            }
            if (proposal.content().contains("@Disabled") && !old.contains("@Disabled")) {
                problems.add("disabling tests is forbidden");
            }
        }
        return problems;
    }

    static String diffSummary(String before, String after) {
        Set<String> a = new HashSet<>(Arrays.asList(before.split("\n")));
        Set<String> b = new HashSet<>(Arrays.asList(after.split("\n")));
        long removed = a.stream().filter(l -> !b.contains(l)).count();
        long added = b.stream().filter(l -> !a.contains(l)).count();
        return "+" + added + "/-" + removed + " lines";
    }
}
