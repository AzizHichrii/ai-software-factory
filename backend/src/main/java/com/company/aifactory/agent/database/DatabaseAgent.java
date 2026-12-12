package com.company.aifactory.agent.database;

import com.company.aifactory.agent.architecture.ArchitectureSpecification;
import com.company.aifactory.agent.common.*;
import com.company.aifactory.llm.LlmModels.Structured;
import com.company.aifactory.llm.StructuredOutputService;
import com.company.aifactory.project.Project;
import com.company.aifactory.shared.Json;
import com.company.aifactory.spec.*;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.stream.Collectors;

/** Agent 3: specifications + architecture -> relational model, SQL, ERD, dictionary (section 4.5). */
@Component
public class DatabaseAgent implements Agent {

    private final StructuredOutputService structured;
    private final SpecService specs;

    public DatabaseAgent(StructuredOutputService structured, SpecService specs) {
        this.structured = structured;
        this.specs = specs;
    }

    @Override
    public AgentType type() {
        return AgentType.DATABASE;
    }

    @Override
    public AgentOutcome run(AgentContext ctx) {
        Project p = ctx.project();
        SpecDocument requirements = specs.latestApproved(DocKind.REQUIREMENTS, p.getId())
                .orElseThrow(() -> new AgentException("Requirements must be approved first"));
        SpecDocument architecture = specs.latestApproved(DocKind.ARCHITECTURE, p.getId())
                .orElseThrow(() -> new AgentException("Architecture must be approved first"));
        ArchitectureSpecification arch = Json.read(architecture.getStructuredContent(), ArchitectureSpecification.class);
        String modules = arch.modules().stream()
                .map(m -> "- " + m.name() + ": " + m.responsibility() + " (entities: "
                        + (m.entities() == null ? "" : String.join(", ", m.entities())) + ")")
                .collect(Collectors.joining("\n"));

        Map<String, String> vars = Map.of("projectName", p.getName(), "requirements", requirements.getStructuredContent(),
                "architecture", modules, "feedback", ctx.feedbackOrEmpty(), "language", p.getLanguage());
        Structured<DatabaseSpecification> result = structured.generate(type(), "database", vars,
                DatabaseSpecification.class, s -> DatabaseSpecValidator.validate(s.normalized()), ctx.execution().getId());
        DatabaseSpecification spec = result.value().normalized();

        DatabaseDesign doc = new DatabaseDesign();
        doc.setProjectId(p.getId());
        doc.setVersion(specs.nextVersion(DocKind.DATABASE, p.getId()));
        specs.latest(DocKind.DATABASE, p.getId()).ifPresent(prev -> doc.setParentVersion(prev.getVersion()));
        doc.setStructuredContent(Json.pretty(spec));
        doc.setRawOutput(result.raw());
        doc.setSqlContent(DatabaseArtifacts.postgresSql(spec));
        doc.setErdSource(DatabaseArtifacts.mermaidErd(spec));
        doc.setContent(DatabaseArtifacts.dataDictionary(spec, p.getName())
                + "\n_Basé sur les exigences v" + requirements.getVersion() + " et l'architecture v" + architecture.getVersion() + "._\n");
        doc.setStatus(SpecDocument.Status.PENDING_APPROVAL);
        doc.setExecutionId(ctx.execution().getId());
        doc.setCreatedBy(ctx.userId());
        specs.save(DocKind.DATABASE, doc);

        AgentOutcome outcome = new AgentOutcome("Data model v" + doc.getVersion() + " generated: "
                + spec.safeEntities().size() + " entities")
                .llm(result.tokensInput(), result.tokensOutput(), result.model(), result.promptVersion())
                .put("documentId", doc.getId());
        // Coherence with the requirements: warn about entities never mentioned there.
        String reqText = (requirements.getStructuredContent() + " " + requirements.getContent()).toLowerCase();
        spec.safeEntities().stream()
                .filter(e -> !reqText.contains(e.name().toLowerCase()) && (e.description() == null
                        || !reqText.contains(e.description().toLowerCase().split(" ")[0])))
                .forEach(e -> outcome.warn("Entity " + e.name() + " is not explicitly mentioned in the requirements"));
        return outcome;
    }
}
