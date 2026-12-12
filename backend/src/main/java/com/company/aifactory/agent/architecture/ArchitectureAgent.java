package com.company.aifactory.agent.architecture;

import com.company.aifactory.agent.common.*;
import com.company.aifactory.llm.LlmModels.Structured;
import com.company.aifactory.llm.StructuredOutputService;
import com.company.aifactory.project.Project;
import com.company.aifactory.rag.RagService;
import com.company.aifactory.shared.Json;
import com.company.aifactory.spec.*;
import org.springframework.stereotype.Component;

import java.util.Map;

/** Agent 2: validated specifications -> architecture, diagrams and ADRs (section 4.4). */
@Component
public class ArchitectureAgent implements Agent {

    private final StructuredOutputService structured;
    private final SpecService specs;
    private final RagService rag;

    public ArchitectureAgent(StructuredOutputService structured, SpecService specs, RagService rag) {
        this.structured = structured;
        this.specs = specs;
        this.rag = rag;
    }

    @Override
    public AgentType type() {
        return AgentType.ARCHITECTURE;
    }

    @Override
    public AgentOutcome run(AgentContext ctx) {
        Project p = ctx.project();
        SpecDocument requirements = specs.latestApproved(DocKind.REQUIREMENTS, p.getId())
                .orElseThrow(() -> new AgentException("Requirements must be approved before generating the architecture"));
        RagService.RagContext context = rag.retrieve(ctx.userId(), "architecture Spring Boot Angular conventions security");
        Map<String, String> vars = Map.of("projectName", p.getName(), "requirements", requirements.getStructuredContent(),
                "feedback", ctx.feedbackOrEmpty(), "ragContext", context.text(), "language", p.getLanguage());
        Structured<ArchitectureSpecification> result = structured.generate(type(), "architecture", vars,
                ArchitectureSpecification.class, ArchitectureSpecification::validate, ctx.execution().getId());
        ArchitectureSpecification spec = result.value();

        Architecture doc = new Architecture();
        doc.setProjectId(p.getId());
        doc.setVersion(specs.nextVersion(DocKind.ARCHITECTURE, p.getId()));
        specs.latest(DocKind.ARCHITECTURE, p.getId()).ifPresent(prev -> doc.setParentVersion(prev.getVersion()));
        doc.setContent(spec.toMarkdown(p.getName()) + "\n_Basée sur les exigences v" + requirements.getVersion() + "._\n");
        doc.setStructuredContent(Json.pretty(spec));
        doc.setRawOutput(result.raw());
        doc.setDiagramSource(spec.componentDiagram());
        doc.setStatus(SpecDocument.Status.PENDING_APPROVAL);
        doc.setExecutionId(ctx.execution().getId());
        doc.setCreatedBy(ctx.userId());
        specs.save(DocKind.ARCHITECTURE, doc);

        return new AgentOutcome("Architecture v" + doc.getVersion() + " generated with " + spec.modules().size()
                + " modules (based on requirements v" + requirements.getVersion() + ")")
                .llm(result.tokensInput(), result.tokensOutput(), result.model(), result.promptVersion())
                .put("documentId", doc.getId())
                .put("ragReferences", context.references());
    }
}
