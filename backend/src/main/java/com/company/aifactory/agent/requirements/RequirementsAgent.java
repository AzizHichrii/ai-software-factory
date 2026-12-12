package com.company.aifactory.agent.requirements;

import com.company.aifactory.agent.common.*;
import com.company.aifactory.llm.LlmModels.Structured;
import com.company.aifactory.llm.StructuredOutputService;
import com.company.aifactory.project.Project;
import com.company.aifactory.rag.RagService;
import com.company.aifactory.shared.Json;
import com.company.aifactory.spec.*;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Agent 1: business need -> structured specifications, with ambiguity detection (section 4.3). */
@Component
public class RequirementsAgent implements Agent {

    static final int CLARITY_THRESHOLD = 40;

    private final StructuredOutputService structured;
    private final SpecService specs;
    private final RagService rag;

    public RequirementsAgent(StructuredOutputService structured, SpecService specs, RagService rag) {
        this.structured = structured;
        this.specs = specs;
        this.rag = rag;
    }

    @Override
    public AgentType type() {
        return AgentType.REQUIREMENTS;
    }

    @Override
    public AgentOutcome run(AgentContext ctx) {
        Project p = ctx.project();
        String need = p.getInitialPrompt() == null ? "" : p.getInitialPrompt().trim();
        if (need.isEmpty()) throw new AgentException("The business need is empty");
        if (need.split("\\s+").length < 6) throw new AgentException("The business need is too vague (fewer than 6 words)");

        RagService.RagContext context = rag.retrieve(ctx.userId(), "specifications conventions " + need);
        Map<String, String> vars = Map.of(
                "projectName", p.getName(), "appType", p.getAppType().name(), "targetStack", p.getTargetStack(),
                "businessNeed", need, "feedback", ctx.feedbackOrEmpty(), "ragContext", context.text(),
                "language", p.getLanguage());
        Structured<RequirementsSpecification> result = structured.generate(type(), "requirements", vars,
                RequirementsSpecification.class, RequirementsSpecification::validate, ctx.execution().getId());
        RequirementsSpecification spec = result.value();

        boolean unclear = Boolean.TRUE.equals(spec.needsClarification())
                && spec.clarityScore() != null && spec.clarityScore() < CLARITY_THRESHOLD;
        Requirement doc = new Requirement();
        doc.setProjectId(p.getId());
        doc.setVersion(specs.nextVersion(DocKind.REQUIREMENTS, p.getId()));
        specs.latest(DocKind.REQUIREMENTS, p.getId()).ifPresent(prev -> doc.setParentVersion(prev.getVersion()));
        doc.setContent(spec.toMarkdown(p.getName()));
        doc.setStructuredContent(Json.pretty(spec));
        doc.setRawOutput(result.raw());
        doc.setSource(SpecDocument.Source.AGENT);
        doc.setStatus(unclear ? SpecDocument.Status.NEEDS_INPUT : SpecDocument.Status.PENDING_APPROVAL);
        doc.setExecutionId(ctx.execution().getId());
        doc.setCreatedBy(ctx.userId());
        specs.save(DocKind.REQUIREMENTS, doc);

        AgentOutcome outcome = new AgentOutcome("Specifications v" + doc.getVersion() + " generated: "
                + spec.functionalRequirements().size() + " functional requirements, " + spec.userStories().size()
                + " user stories, clarity " + spec.clarityScore() + "/100")
                .llm(result.tokensInput(), result.tokensOutput(), result.model(), result.promptVersion())
                .needsInput(unclear)
                .put("documentId", doc.getId())
                .put("ragReferences", context.references());
        if (unclear) outcome.warn("The need is not clear enough: answer the open questions and regenerate");
        if (result.attempts() > 1) outcome.warn("The LLM output needed one repair attempt");
        spec.openQuestions().forEach(q -> outcome.warn("Open question: " + q));
        return outcome;
    }
}
