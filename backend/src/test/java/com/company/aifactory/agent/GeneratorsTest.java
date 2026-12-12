package com.company.aifactory.agent;

import com.company.aifactory.agent.correction.CorrectionAgent;
import com.company.aifactory.agent.database.DatabaseSpecification;
import com.company.aifactory.agent.testing.TestGenerator;
import com.company.aifactory.artifact.GeneratedFile;
import com.company.aifactory.artifact.StorageService;
import com.company.aifactory.llm.MockLlmClient;
import com.company.aifactory.llm.StructuredOutputService;
import com.company.aifactory.llm.LlmModels.LlmRequest;
import com.company.aifactory.agent.common.AgentType;
import com.company.aifactory.shared.Json;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeneratorsTest {

    private static final String HR_NEED = "Je souhaite une application de gestion des ressources humaines permettant de gérer "
            + "les employés, les départements, les demandes de congé et leur validation par les responsables.";

    private DatabaseSpecification mockModel() {
        String json = new MockLlmClient().complete(new LlmRequest(AgentType.DATABASE, "database", "v1", "s",
                "<business_need>" + HR_NEED + "</business_need>", null)).content();
        return Json.read(json, DatabaseSpecification.class).normalized();
    }

    @Test
    void mockProviderDetectsTheHrDomain() {
        assertThat(mockModel().entities()).extracting(DatabaseSpecification.Entity::name)
                .containsExactly("Department", "Employee", "LeaveRequest");
    }

    @Test
    void generatedTestsAreStructurallyValid() {
        List<GeneratedFile> tests = TestGenerator.generate("com.generated.rh", mockModel());
        assertThat(tests).extracting(GeneratedFile::path)
                .contains("backend/src/test/java/com/generated/rh/employee/EmployeeServiceTest.java",
                        "backend/src/test/java/com/generated/rh/ApplicationIntegrationTest.java");
        for (GeneratedFile f : tests) {
            if (!f.path().endsWith(".java")) continue;
            long open = f.content().chars().filter(c -> c == '{').count();
            long close = f.content().chars().filter(c -> c == '}').count();
            assertThat(open).as(f.path()).isEqualTo(close);
        }
        String it = tests.stream().filter(t -> t.path().endsWith("ApplicationIntegrationTest.java")).findFirst().orElseThrow().content();
        // LeaveRequest requires an employee: it must be created after Employee.
        assertThat(it.indexOf("// Employee")).isLessThan(it.indexOf("// LeaveRequest"));
        assertThat(it).contains("\\\"employeeId\\\":\" + ids.get(\"Employee\")");
    }

    @Test
    void extractsJsonFromFencedAnswers() {
        assertThat(StructuredOutputService.extractJson("```json\n{\"a\":1}\n```")).isEqualTo("{\"a\":1}");
        assertThatThrownBy(() -> StructuredOutputService.extractJson("no json")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsUnsafePaths() {
        Path base = Path.of("/tmp/ws");
        for (String bad : List.of("../etc/passwd", "/etc/passwd", "a/../../b", "C:\\x", "a\\b")) {
            assertThatThrownBy(() -> StorageService.safeResolve(base, bad)).as(bad).isInstanceOf(IllegalArgumentException.class);
        }
        assertThat(StorageService.safeResolve(base, "backend/pom.xml")).isEqualTo(Path.of("/tmp/ws/backend/pom.xml"));
    }

    @Test
    void correctionGuardrailsForbidTestDeletionAndConfigChanges() {
        String test = "package x;\nclass ATest {\n @Test void a(){}\n @Test void b(){}\n}\n";
        Map<String, String> files = Map.of("backend/src/test/java/x/ATest.java", test, "backend/pom.xml", "<project/>");
        assertThat(CorrectionAgent.check(new CorrectionAgent.Proposal("backend/src/test/java/x/ATest.java",
                "package x;\nclass ATest {\n @Test void a(){}\n}\n", "drop b"), files))
                .anyMatch(p -> p.contains("deleting tests"));
        assertThat(CorrectionAgent.check(new CorrectionAgent.Proposal("backend/pom.xml", "package x;", "deps"), files))
                .isNotEmpty();
        assertThat(CorrectionAgent.check(new CorrectionAgent.Proposal("", "", "none"), files))
                .anyMatch(p -> p.contains("safe fix"));
    }
}
