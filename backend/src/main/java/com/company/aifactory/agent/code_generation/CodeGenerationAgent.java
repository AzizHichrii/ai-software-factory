package com.company.aifactory.agent.code_generation;

import com.company.aifactory.agent.architecture.UmlDiagrams;
import com.company.aifactory.agent.common.*;
import com.company.aifactory.agent.requirements.RequirementsSpecification;
import com.company.aifactory.agent.database.DatabaseSpecValidator;
import com.company.aifactory.agent.database.DatabaseSpecification;
import com.company.aifactory.agent.database.Naming;
import com.company.aifactory.artifact.Artifact;
import com.company.aifactory.artifact.ArtifactService;
import com.company.aifactory.artifact.GeneratedFile;
import com.company.aifactory.artifact.StorageService;
import com.company.aifactory.project.Project;
import com.company.aifactory.shared.Hashing;
import com.company.aifactory.shared.Json;
import com.company.aifactory.spec.*;
import org.springframework.stereotype.Component;

import java.nio.file.Path;
import java.util.*;

/**
 * Agent 4: validated data model -> Spring Boot + Angular project (section 4.6).
 * Builds a generation plan, validates it with deterministic rules, then renders templates module by module.
 */
@Component
public class CodeGenerationAgent implements Agent {

    public record ApiContract(String entity, String method, String path, String request, String response) {}

    public record GenerationPlan(String basePackage, String artifactId, List<String> modules, List<String> order,
                                 List<ApiContract> contracts, List<String> expectedTests, int fileCount) {}

    private final SpecService specs;
    private final ArtifactService artifacts;

    public CodeGenerationAgent(SpecService specs, ArtifactService artifacts) {
        this.specs = specs;
        this.artifacts = artifacts;
    }

    @Override
    public AgentType type() {
        return AgentType.CODE_GENERATION;
    }

    @Override
    public AgentOutcome run(AgentContext ctx) {
        Project p = ctx.project();
        SpecDocument design = specs.latestApproved(DocKind.DATABASE, p.getId())
                .orElseThrow(() -> new AgentException("The data model must be approved before generating code"));
        SpecDocument requirements = specs.latestApproved(DocKind.REQUIREMENTS, p.getId())
                .orElseThrow(() -> new AgentException("Requirements must be approved first"));
        SpecDocument architecture = specs.latestApproved(DocKind.ARCHITECTURE, p.getId())
                .orElseThrow(() -> new AgentException("Architecture must be approved first"));

        DatabaseSpecification spec = Json.read(design.getStructuredContent(), DatabaseSpecification.class).normalized();
        List<String> errors = DatabaseSpecValidator.validate(spec);
        if (!errors.isEmpty()) throw new AgentException("The approved data model is invalid: " + String.join("; ", errors));

        List<EntityModel> models = spec.safeEntities().stream().map(EntityModel::of).toList();
        String slug = slug(p.getName());
        String basePackage = "com.generated." + slug.replace("-", "");
        String artifactId = slug;

        List<GeneratedFile> files = new ArrayList<>();
        files.addAll(new BackendGenerator(basePackage).generate(artifactId, p.getName(), models,
                ((DatabaseDesign) design).getSqlContent()));
        files.addAll(new FrontendGenerator().generate(artifactId, p.getName(), models));
        files.addAll(docs(p, requirements, (Architecture) architecture, (DatabaseDesign) design, models, artifactId));

        GenerationPlan plan = plan(basePackage, artifactId, models, files.size() + 2);
        validatePlan(plan, files);
        files.add(new GeneratedFile("docs/generation-plan.json", Json.pretty(plan), Artifact.Type.MANIFEST, "CODE_GENERATION"));
        files.add(new GeneratedFile("manifest.json", manifest(files, p, design), Artifact.Type.MANIFEST, "CODE_GENERATION"));

        int version = artifacts.storeNewVersion(p.getId(), ctx.execution().getId(), files);
        return new AgentOutcome("Code version v" + version + " generated: " + files.size() + " files, "
                + models.size() + " modules (" + String.join(", ", models.stream().map(EntityModel::name).toList()) + ")")
                .llm(0, 0, "deterministic-templates", "templates-v1")
                .put("codeVersion", version)
                .put("plan", plan)
                .warn("Business rules beyond CRUD (e.g. approval workflows) are not generated and must be implemented manually");
    }

    static String slug(String name) {
        String s = Naming.kebab(Naming.pascal(name));
        if (s.isEmpty() || !Character.isLetter(s.charAt(0))) s = "app-" + s;
        if (s.length() > 40) s = s.substring(0, 40).replaceAll("-+$", "");
        if (Naming.RESERVED.contains(s.replace("-", ""))) s = s + "-app";
        return s.isEmpty() ? "app" : s;
    }

    private GenerationPlan plan(String basePackage, String artifactId, List<EntityModel> models, int fileCount) {
        List<ApiContract> contracts = new ArrayList<>();
        List<String> tests = new ArrayList<>();
        for (EntityModel m : models) {
            String base = "/api/" + m.path();
            contracts.add(new ApiContract(m.name(), "GET", base, null, m.name() + "Response[]"));
            contracts.add(new ApiContract(m.name(), "GET", base + "/{id}", null, m.name() + "Response"));
            contracts.add(new ApiContract(m.name(), "POST", base, m.name() + "CreateRequest", m.name() + "Response"));
            contracts.add(new ApiContract(m.name(), "PUT", base + "/{id}", m.name() + "UpdateRequest", m.name() + "Response"));
            contracts.add(new ApiContract(m.name(), "DELETE", base + "/{id}", null, null));
            tests.add(m.name() + "ServiceTest");
            tests.add(m.name() + "ControllerTest");
            tests.add(m.fileBase() + ".service.spec.ts");
        }
        tests.add("ApplicationIntegrationTest");
        List<String> order = EntityModel.creationOrder(models).stream().map(EntityModel::name).toList();
        return new GenerationPlan(basePackage, artifactId, models.stream().map(EntityModel::name).toList(), order,
                contracts, tests, fileCount);
    }

    /** Deterministic plan checks (9.3) before anything is written. */
    private void validatePlan(GenerationPlan plan, List<GeneratedFile> files) {
        Set<String> paths = new HashSet<>();
        Path sandbox = Path.of("/sandbox");
        for (GeneratedFile f : files) {
            StorageService.safeResolve(sandbox, f.path());
            if (!paths.add(f.path())) throw new AgentException("Generation plan produces the same file twice: " + f.path());
        }
        Set<String> routes = new HashSet<>();
        for (ApiContract c : plan.contracts()) {
            if (!routes.add(c.method() + " " + c.path())) throw new AgentException("Duplicate API route " + c.path());
        }
        if (!plan.basePackage().matches("[a-z][a-z0-9]*(\\.[a-z][a-z0-9]*)*")) {
            throw new AgentException("Invalid Java package " + plan.basePackage());
        }
    }

    private List<GeneratedFile> docs(Project p, SpecDocument requirements, Architecture architecture, DatabaseDesign design,
                                     List<EntityModel> models, String artifactId) {
        List<GeneratedFile> out = new ArrayList<>();
        out.add(doc("docs/specifications.md", requirements.getContent()));
        out.add(doc("docs/architecture.md", architecture.getContent()));
        out.add(doc("docs/data-model.md", design.getContent()));
        out.add(new GeneratedFile("docs/diagrams/components.mmd", nz(architecture.getDiagramSource()), Artifact.Type.DIAGRAM, "ARCHITECTURE"));
        out.add(new GeneratedFile("docs/diagrams/erd.mmd", nz(design.getErdSource()), Artifact.Type.DIAGRAM, "DATABASE"));
        RequirementsSpecification req = Json.read(requirements.getStructuredContent(), RequirementsSpecification.class);
        DatabaseSpecification model = Json.read(design.getStructuredContent(), DatabaseSpecification.class).normalized();
        out.add(new GeneratedFile("docs/diagrams/use-cases.mmd", nz(UmlDiagrams.useCases(req, p.getName())), Artifact.Type.DIAGRAM, "ARCHITECTURE"));
        out.add(new GeneratedFile("docs/diagrams/classes.mmd", nz(UmlDiagrams.classes(model)), Artifact.Type.DIAGRAM, "ARCHITECTURE"));
        out.add(new GeneratedFile("docs/diagrams/sequence-create.mmd", nz(UmlDiagrams.creationSequence(model)), Artifact.Type.DIAGRAM, "ARCHITECTURE"));
        out.add(new GeneratedFile("database/V1__init.sql", nz(design.getSqlContent()), Artifact.Type.SQL, "DATABASE"));
        out.add(doc("tests/README.md", """
                # Tests

                - Backend: `backend/src/test/java` — service unit tests (JUnit 5 + Mockito), controller tests (MockMvc)
                  and an end-to-end CRUD integration test on an in-memory H2 database. Run: `cd backend && mvn test`.
                - Frontend: `frontend/src/app/**/*.spec.ts` — HTTP service tests. Run: `cd frontend && npm install && npx ng test`
                  (needs a local Chrome).
                - Reports produced by the AI Software Factory are in `docs/test-report.md` and `docs/review-report.md`.
                """));
        out.add(new GeneratedFile("docker-compose.yml", compose(artifactId), Artifact.Type.CONFIG, "CODE_GENERATION"));
        out.add(new GeneratedFile(".gitignore", "target/\nnode_modules/\ndist/\n.angular/\n.env\n", Artifact.Type.CONFIG, "CODE_GENERATION"));
        out.add(doc("README.md", readme(p, models)));
        return out;
    }

    private static GeneratedFile doc(String path, String content) {
        return new GeneratedFile(path, nz(content), Artifact.Type.DOCUMENT, "CODE_GENERATION");
    }

    private static String compose(String artifactId) {
        return Tpl.render("""
                # Starts the generated application: PostgreSQL + Spring Boot API + Angular (nginx).
                services:
                  db:
                    image: postgres:16-alpine
                    environment:
                      POSTGRES_DB: app
                      POSTGRES_USER: app
                      POSTGRES_PASSWORD: ${DB_PASSWORD:-app}
                    volumes:
                      - db-data:/var/lib/postgresql/data
                    healthcheck:
                      test: ["CMD-SHELL", "pg_isready -U app -d app"]
                      interval: 5s
                      retries: 10
                  backend:
                    build: ./backend
                    container_name: @@name@@-backend
                    environment:
                      DB_URL: jdbc:postgresql://db:5432/app
                      DB_USER: app
                      DB_PASSWORD: ${DB_PASSWORD:-app}
                      CORS_ORIGINS: http://localhost:4200,http://localhost:8081
                    depends_on:
                      db:
                        condition: service_healthy
                    ports:
                      - "8080:8080"
                  frontend:
                    build: ./frontend
                    depends_on:
                      - backend
                    ports:
                      - "8081:80"
                volumes:
                  db-data:
                """, Map.of("name", artifactId));
    }

    private static String readme(Project p, List<EntityModel> models) {
        StringBuilder api = new StringBuilder();
        for (EntityModel m : models) {
            api.append("| ").append(m.name()).append(" | `/api/").append(m.path()).append("` |\n");
        }
        return "# " + p.getName() + "\n\n"
                + (p.getDescription() == null ? "" : p.getDescription() + "\n\n")
                + "Application generated by **AI Software Factory** (Spring Boot 3 / Java 21, Angular 19, PostgreSQL).\n\n"
                + "## Prerequisites\n\n- Docker Desktop (simplest), or\n- Java 21 + Maven 3.9, Node.js 22, PostgreSQL 16\n\n"
                + "## Start with Docker\n\n```bash\ndocker compose up --build\n```\n\n"
                + "- Frontend: http://localhost:8081\n- API: http://localhost:8080/api\n- OpenAPI: http://localhost:8080/swagger-ui.html\n\n"
                + "## Environment variables\n\n| Variable | Default | Role |\n|---|---|---|\n"
                + "| `DB_URL` | `jdbc:postgresql://localhost:5432/app` | JDBC URL |\n| `DB_USER` | `app` | Database user |\n"
                + "| `DB_PASSWORD` | `app` | Database password (change it!) |\n| `CORS_ORIGINS` | `http://localhost:4200` | Allowed frontend origins |\n\n"
                + "## Run locally without Docker\n\n```bash\n# database: create database 'app' (user/password app)\ncd backend && mvn spring-boot:run\n"
                + "cd frontend && npm install && npx ng serve   # http://localhost:4200\n```\n\n"
                + "The database schema is created by Flyway (`backend/src/main/resources/db/migration`).\n\n"
                + "## Tests\n\n```bash\ncd backend && mvn test\ncd frontend && npx ng test\n```\n\n"
                + "## REST resources\n\n| Resource | Base path |\n|---|---|\n" + api
                + "\nEach resource exposes `GET /`, `GET /{id}`, `POST /`, `PUT /{id}` and `DELETE /{id}`.\n\n"
                + "## Documentation\n\nSee `docs/` (specifications, architecture, data model, diagrams, test and review reports).\n\n"
                + "## Known limits\n\n- Generated code covers CRUD operations and validations; specific business workflows must be completed manually.\n"
                + "- No authentication is generated for the application itself.\n";
    }

    private static String manifest(List<GeneratedFile> files, Project p, SpecDocument design) {
        List<Map<String, Object>> entries = new ArrayList<>();
        for (GeneratedFile f : files) {
            entries.add(Map.of("path", f.path(), "type", f.type().name(), "producer", f.producer(),
                    "sha256", Hashing.sha256(f.content())));
        }
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("project", p.getName());
        m.put("generator", "AI Software Factory - Code Generation Agent (templates-v1)");
        m.put("dataModelVersion", design.getVersion());
        m.put("files", entries);
        return Json.pretty(m);
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
