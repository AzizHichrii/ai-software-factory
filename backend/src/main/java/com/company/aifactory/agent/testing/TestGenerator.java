package com.company.aifactory.agent.testing;

import com.company.aifactory.agent.database.DatabaseSpecification;
import com.company.aifactory.agent.database.DatabaseSpecification.Field;
import com.company.aifactory.agent.database.DatabaseSpecification.Relation;
import com.company.aifactory.agent.database.Naming;
import com.company.aifactory.artifact.Artifact;
import com.company.aifactory.artifact.GeneratedFile;

import java.util.*;

/**
 * Generates JUnit 5 tests for the generated backend: service unit tests (Mockito), controller tests
 * (MockMvc slice) and an end-to-end CRUD integration test on H2. Nominal and error cases are covered.
 */
public final class TestGenerator {

    public static final String PRODUCER = "TESTING";

    private TestGenerator() {}

    public static List<GeneratedFile> generate(String basePackage, DatabaseSpecification spec) {
        String root = "backend/src/test/java/" + basePackage.replace('.', '/') + "/";
        List<DatabaseSpecification.Entity> entities = spec.safeEntities();
        List<GeneratedFile> files = new ArrayList<>();
        for (DatabaseSpecification.Entity e : entities) {
            String pkg = e.name().toLowerCase(Locale.ROOT);
            files.add(test(root + pkg + "/" + e.name() + "ServiceTest.java", serviceTest(basePackage, e)));
            files.add(test(root + pkg + "/" + e.name() + "ControllerTest.java", controllerTest(basePackage, e)));
        }
        files.add(test(root + "ApplicationIntegrationTest.java", integrationTest(basePackage, entities)));
        files.add(new GeneratedFile("backend/src/test/resources/application.yml", TEST_YML, Artifact.Type.CONFIG, PRODUCER));
        return files;
    }

    static final String TEST_YML = """
            spring:
              datasource:
                url: jdbc:h2:mem:testdb;MODE=PostgreSQL;DB_CLOSE_DELAY=-1
                driver-class-name: org.h2.Driver
                username: sa
                password: ""
              jpa:
                open-in-view: false
                hibernate:
                  ddl-auto: create-drop
                properties:
                  hibernate.globally_quoted_identifiers: true
              flyway:
                enabled: false
            """;

    private static GeneratedFile test(String path, String content) {
        return new GeneratedFile(path, content, Artifact.Type.TEST, PRODUCER);
    }

    private static String path(DatabaseSpecification.Entity e) {
        return Naming.kebab(Naming.plural(e.name()));
    }

    private static String serviceTest(String base, DatabaseSpecification.Entity e) {
        String pkg = base + "." + e.name().toLowerCase(Locale.ROOT);
        StringBuilder mocks = new StringBuilder();
        StringBuilder imports = new StringBuilder();
        e.safeRelations().stream().map(Relation::target).filter(t -> !t.equals(e.name())).distinct().sorted().forEach(t -> {
            imports.append("import ").append(base).append('.').append(t.toLowerCase(Locale.ROOT)).append('.').append(t)
                    .append("Repository;\n");
            mocks.append("    @Mock\n    private ").append(t).append("Repository ").append(Naming.camel(t)).append("Repository;\n\n");
        });
        String N = e.name();
        return "package " + pkg + ";\n\n"
                + "import " + base + ".common.ResourceNotFoundException;\n" + imports
                + "import org.junit.jupiter.api.Test;\n"
                + "import org.junit.jupiter.api.extension.ExtendWith;\n"
                + "import org.mockito.InjectMocks;\n"
                + "import org.mockito.Mock;\n"
                + "import org.mockito.junit.jupiter.MockitoExtension;\n\n"
                + "import java.util.List;\n"
                + "import java.util.Optional;\n\n"
                + "import static org.junit.jupiter.api.Assertions.*;\n"
                + "import static org.mockito.ArgumentMatchers.any;\n"
                + "import static org.mockito.Mockito.*;\n\n"
                + "@ExtendWith(MockitoExtension.class)\n"
                + "class " + N + "ServiceTest {\n\n"
                + "    @Mock\n    private " + N + "Repository repository;\n\n" + mocks
                + "    @InjectMocks\n    private " + N + "Service service;\n\n"
                + "    @Test\n    void findAllMapsEveryEntity() {\n"
                + "        " + N + " entity = new " + N + "();\n        entity.setId(1L);\n"
                + "        when(repository.findAll()).thenReturn(List.of(entity));\n\n"
                + "        var result = service.findAll();\n\n"
                + "        assertEquals(1, result.size());\n        assertEquals(1L, result.get(0).id());\n    }\n\n"
                + "    @Test\n    void findByIdThrowsWhenMissing() {\n"
                + "        when(repository.findById(42L)).thenReturn(Optional.empty());\n\n"
                + "        assertThrows(ResourceNotFoundException.class, () -> service.findById(42L));\n    }\n\n"
                + "    @Test\n    void deleteThrowsWhenMissingAndDeletesNothing() {\n"
                + "        when(repository.findById(7L)).thenReturn(Optional.empty());\n\n"
                + "        assertThrows(ResourceNotFoundException.class, () -> service.delete(7L));\n"
                + "        verify(repository, never()).delete(any());\n    }\n\n"
                + "    @Test\n    void deleteRemovesExistingEntity() {\n"
                + "        " + N + " entity = new " + N + "();\n        entity.setId(3L);\n"
                + "        when(repository.findById(3L)).thenReturn(Optional.of(entity));\n\n"
                + "        service.delete(3L);\n\n"
                + "        verify(repository).delete(entity);\n    }\n}\n";
    }

    private static String controllerTest(String base, DatabaseSpecification.Entity e) {
        String pkg = base + "." + e.name().toLowerCase(Locale.ROOT);
        String N = e.name();
        boolean hasRequired = e.safeFields().stream().anyMatch(Field::required)
                || e.safeRelations().stream().anyMatch(Relation::required);
        String invalid = hasRequired
                ? "    @Test\n    void createRejectsInvalidBody() throws Exception {\n"
                + "        mvc.perform(post(\"/api/" + path(e) + "\").contentType(MediaType.APPLICATION_JSON).content(\"{}\"))\n"
                + "                .andExpect(status().isBadRequest())\n"
                + "                .andExpect(jsonPath(\"$.fieldErrors\").exists());\n"
                + "        verifyNoInteractions(service);\n    }\n\n"
                : "";
        return "package " + pkg + ";\n\n"
                + "import " + base + ".common.ResourceNotFoundException;\n"
                + "import org.junit.jupiter.api.Test;\n"
                + "import org.springframework.beans.factory.annotation.Autowired;\n"
                + "import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;\n"
                + "import org.springframework.http.MediaType;\n"
                + "import org.springframework.test.context.bean.override.mockito.MockitoBean;\n"
                + "import org.springframework.test.web.servlet.MockMvc;\n\n"
                + "import java.util.List;\n\n"
                + "import static org.mockito.Mockito.*;\n"
                + "import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;\n"
                + "import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;\n\n"
                + "@WebMvcTest(" + N + "Controller.class)\n"
                + "class " + N + "ControllerTest {\n\n"
                + "    @Autowired\n    private MockMvc mvc;\n\n"
                + "    @MockitoBean\n    private " + N + "Service service;\n\n"
                + "    @Test\n    void listReturnsOk() throws Exception {\n"
                + "        when(service.findAll()).thenReturn(List.of());\n\n"
                + "        mvc.perform(get(\"/api/" + path(e) + "\"))\n"
                + "                .andExpect(status().isOk())\n"
                + "                .andExpect(jsonPath(\"$\").isArray());\n    }\n\n"
                + "    @Test\n    void unknownIdReturnsNotFound() throws Exception {\n"
                + "        when(service.findById(99L)).thenThrow(new ResourceNotFoundException(\"" + N + "\", 99L));\n\n"
                + "        mvc.perform(get(\"/api/" + path(e) + "/99\"))\n"
                + "                .andExpect(status().isNotFound())\n"
                + "                .andExpect(jsonPath(\"$.status\").value(404));\n    }\n\n"
                + invalid
                + "    @Test\n    void deleteReturnsNoContent() throws Exception {\n"
                + "        mvc.perform(delete(\"/api/" + path(e) + "/5\")).andExpect(status().isNoContent());\n"
                + "        verify(service).delete(5L);\n    }\n}\n";
    }

    private static String integrationTest(String base, List<DatabaseSpecification.Entity> entities) {
        List<DatabaseSpecification.Entity> ordered = creationOrder(entities);
        StringBuilder create = new StringBuilder();
        StringBuilder cleanup = new StringBuilder();
        int seed = 1;
        for (DatabaseSpecification.Entity e : ordered) {
            StringBuilder body = new StringBuilder("\"{\"");
            List<String> parts = new ArrayList<>();
            for (Field f : e.safeFields()) {
                parts.add("\"\\\"" + f.name() + "\\\":" + jsonEscape(sample(f, seed)) + "\"");
            }
            for (Relation r : e.safeRelations()) {
                if (r.required()) parts.add("\"\\\"" + r.fieldName() + "Id\\\":\" + ids.get(\"" + r.target() + "\")");
            }
            body.append(" + ").append(String.join(" + \",\" + ", parts)).append(" + \"}\"");
            String p = path(e);
            create.append("        // ").append(e.name()).append('\n')
                    .append("        String ").append(Naming.camel(e.name())).append("Body = ").append(body).append(";\n")
                    .append("        ids.put(\"").append(e.name()).append("\", createAndCheck(\"/api/").append(p).append("\", ")
                    .append(Naming.camel(e.name())).append("Body));\n")
                    .append("        mvc.perform(put(\"/api/").append(p).append("/\" + ids.get(\"").append(e.name())
                    .append("\")).contentType(MediaType.APPLICATION_JSON).content(").append(Naming.camel(e.name()))
                    .append("Body))\n                .andExpect(status().isOk());\n")
                    .append("        mvc.perform(get(\"/api/").append(p).append("\")).andExpect(status().isOk())\n")
                    .append("                .andExpect(jsonPath(\"$.length()\").value(1));\n\n");
            cleanup.insert(0, "        mvc.perform(delete(\"/api/" + p + "/\" + ids.get(\"" + e.name()
                    + "\"))).andExpect(status().isNoContent());\n        mvc.perform(get(\"/api/" + p + "/\" + ids.get(\""
                    + e.name() + "\"))).andExpect(status().isNotFound());\n");
            seed++;
        }
        return "package " + base + ";\n\n"
                + "import com.jayway.jsonpath.JsonPath;\n"
                + "import org.junit.jupiter.api.Test;\n"
                + "import org.springframework.beans.factory.annotation.Autowired;\n"
                + "import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;\n"
                + "import org.springframework.boot.test.context.SpringBootTest;\n"
                + "import org.springframework.http.MediaType;\n"
                + "import org.springframework.test.web.servlet.MockMvc;\n\n"
                + "import java.util.HashMap;\n"
                + "import java.util.Map;\n\n"
                + "import static org.junit.jupiter.api.Assertions.assertNotNull;\n"
                + "import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;\n"
                + "import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;\n\n"
                + "/** End-to-end CRUD scenario on an in-memory database: create, update, list, delete for every resource. */\n"
                + "@SpringBootTest\n@AutoConfigureMockMvc\n"
                + "class ApplicationIntegrationTest {\n\n"
                + "    @Autowired\n    private MockMvc mvc;\n\n"
                + "    @Test\n    void fullCrudScenario() throws Exception {\n"
                + "        Map<String, Long> ids = new HashMap<>();\n\n"
                + create + cleanup
                + "    }\n\n"
                + "    private Long createAndCheck(String url, String body) throws Exception {\n"
                + "        String json = mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body))\n"
                + "                .andExpect(status().isCreated())\n"
                + "                .andExpect(jsonPath(\"$.id\").exists())\n"
                + "                .andReturn().getResponse().getContentAsString();\n"
                + "        Number id = JsonPath.read(json, \"$.id\");\n"
                + "        assertNotNull(id);\n"
                + "        mvc.perform(get(url + \"/\" + id)).andExpect(status().isOk());\n"
                + "        return id.longValue();\n"
                + "    }\n}\n";
    }

    static String sample(Field f, int seed) {
        return switch (f.type()) {
            case STRING -> {
                String v = f.name().toLowerCase(Locale.ROOT).contains("email") ? "user" + seed + "@example.com" : f.name() + seed;
                int max = f.maxLength() == null ? 255 : f.maxLength();
                yield "\"" + (v.length() > max ? v.substring(v.length() - max) : v) + "\"";
            }
            case TEXT -> "\"Sample text " + seed + "\"";
            case INTEGER, LONG -> String.valueOf(seed);
            case DECIMAL -> seed + ".50";
            case BOOLEAN -> "true";
            case DATE -> "\"2026-01-1" + (seed % 10) + "\"";
            case DATETIME -> "\"2026-01-1" + (seed % 10) + "T10:00:00\"";
            case ENUM -> "\"" + f.enumValues().get(0) + "\"";
        };
    }

    /** Escapes a JSON literal so it can sit inside a Java string literal. */
    private static String jsonEscape(String json) {
        return json.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    static List<DatabaseSpecification.Entity> creationOrder(List<DatabaseSpecification.Entity> all) {
        List<DatabaseSpecification.Entity> ordered = new ArrayList<>();
        Set<String> done = new HashSet<>();
        boolean progress = true;
        while (progress && ordered.size() < all.size()) {
            progress = false;
            for (DatabaseSpecification.Entity e : all) {
                if (done.contains(e.name())) continue;
                if (e.safeRelations().stream().filter(Relation::required).allMatch(r -> done.contains(r.target()))) {
                    ordered.add(e);
                    done.add(e.name());
                    progress = true;
                }
            }
        }
        if (ordered.size() < all.size()) throw new IllegalStateException("Cycle between required relations");
        return ordered;
    }

    /** Number of @Test methods in a Java source (used to forbid corrections that delete tests). */
    public static int countTests(String source) {
        int count = 0;
        int i = 0;
        while ((i = source.indexOf("@Test", i)) >= 0) {
            count++;
            i += 5;
        }
        return count;
    }
}
