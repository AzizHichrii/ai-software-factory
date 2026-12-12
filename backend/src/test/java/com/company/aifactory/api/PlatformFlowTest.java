package com.company.aifactory.api;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** End-to-end platform scenario with the mock LLM provider (13.4) and access-control checks (13.5). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class PlatformFlowTest {

    private static final String NEED = "Je souhaite une application de gestion des ressources humaines permettant de gérer "
            + "les employés, les départements, les demandes de congé et leur validation par les responsables. "
            + "Un employé peut consulter son profil et créer une demande de congé. Un responsable peut accepter ou "
            + "refuser les demandes de son équipe. Un administrateur peut gérer les employés et les départements.";

    @Autowired
    private MockMvc mvc;

    private final ObjectMapper json = new ObjectMapper();

    private String register(String email) throws Exception {
        MvcResult r = mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"" + email + "\",\"password\":\"Secret123\",\"firstName\":\"A\",\"lastName\":\"B\"}"))
                .andExpect(status().isCreated()).andReturn();
        return "Bearer " + json.readTree(r.getResponse().getContentAsString()).get("accessToken").asText();
    }

    private JsonNode call(MvcResult r) throws Exception {
        return json.readTree(r.getResponse().getContentAsString());
    }

    private JsonNode waitWorkflow(String token, String workflowId, String... expected) throws Exception {
        for (int i = 0; i < 100; i++) {
            JsonNode wf = call(mvc.perform(get("/api/workflows/" + workflowId).header("Authorization", token)).andReturn());
            for (String s : expected) if (s.equals(wf.get("status").asText())) return wf;
            Thread.sleep(200);
        }
        throw new AssertionError("Workflow did not reach " + String.join("/", expected));
    }

    private void approveLatest(String token, String projectId, String collection, String items) throws Exception {
        JsonNode versions = call(mvc.perform(get("/api/projects/" + projectId + "/" + collection).header("Authorization", token))
                .andExpect(status().isOk()).andReturn());
        String id = versions.get(0).get("id").asText();
        mvc.perform(post("/api/" + items + "/" + id + "/approve").header("Authorization", token)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"comment\":\"ok\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
    }

    @Test
    void securityRulesAreEnforced() throws Exception {
        mvc.perform(get("/api/projects")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@x.io\",\"password\":\"wrong-pass1\"}"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.message").value("Invalid email or password"));
        mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"bad\",\"password\":\"short\",\"firstName\":\"\",\"lastName\":\"B\"}"))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.fieldErrors.email").exists());

        String alice = register("alice@test.io");
        String bob = register("bob@test.io");
        String projectId = call(mvc.perform(post("/api/projects").header("Authorization", alice)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Private\",\"initialPrompt\":\"" + NEED + "\",\"appType\":\"WEB_WITH_API\",\"language\":\"fr\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();
        mvc.perform(get("/api/projects/" + projectId).header("Authorization", bob)).andExpect(status().isNotFound());
        mvc.perform(get("/api/admin/users").header("Authorization", bob)).andExpect(status().isForbidden());
    }

    @Test
    void fullWorkflowFromNeedToExport() throws Exception {
        String token = register("carol@test.io");
        String projectId = call(mvc.perform(post("/api/projects").header("Authorization", token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Gestion RH\",\"description\":\"Démo\",\"initialPrompt\":\"" + NEED
                        + "\",\"appType\":\"WEB_WITH_API\",\"language\":\"fr\"}"))
                .andExpect(status().isCreated()).andReturn()).get("id").asText();

        String wfId = call(mvc.perform(post("/api/projects/" + projectId + "/workflows").header("Authorization", token))
                .andExpect(status().isAccepted()).andReturn()).get("id").asText();
        mvc.perform(post("/api/projects/" + projectId + "/workflows").header("Authorization", token))
                .andExpect(status().isConflict());

        waitWorkflow(token, wfId, "WAITING_FOR_APPROVAL");
        // Architecture cannot be generated before the requirements are approved.
        mvc.perform(post("/api/projects/" + projectId + "/architecture/generate").header("Authorization", token))
                .andExpect(status().isConflict());
        approveLatest(token, projectId, "requirements", "requirements");
        waitWorkflow(token, wfId, "WAITING_FOR_APPROVAL");
        approveLatest(token, projectId, "architecture", "architectures");
        waitWorkflow(token, wfId, "WAITING_FOR_APPROVAL");
        approveLatest(token, projectId, "database-design", "database-designs");

        JsonNode done = waitWorkflow(token, wfId, "COMPLETED", "FAILED");
        // The runner is disabled in tests: the review must refuse to declare success.
        assertThat(done.get("message").asText()).contains("NEEDS_REVISION");

        JsonNode executions = call(mvc.perform(get("/api/workflows/" + wfId + "/executions").header("Authorization", token)).andReturn());
        List<String> steps = new ArrayList<>();
        executions.forEach(e -> steps.add(e.get("agentType").asText()));
        assertThat(steps).containsExactly("REQUIREMENTS", "ARCHITECTURE", "DATABASE", "CODE_GENERATION", "TESTING", "REVIEW");

        JsonNode artifacts = call(mvc.perform(get("/api/projects/" + projectId + "/artifacts").header("Authorization", token)).andReturn());
        assertThat(artifacts.get("latestVersion").asInt()).isEqualTo(2);
        List<String> paths = new ArrayList<>();
        artifacts.get("files").forEach(f -> paths.add(f.get("path").asText()));
        assertThat(paths).contains("backend/pom.xml", "frontend/package.json", "README.md", "docker-compose.yml",
                "backend/src/main/java/com/generated/gestionrh/employee/EmployeeController.java",
                "backend/src/test/java/com/generated/gestionrh/ApplicationIntegrationTest.java");

        JsonNode reviews = call(mvc.perform(get("/api/projects/" + projectId + "/review-reports").header("Authorization", token)).andReturn());
        assertThat(reviews.get(0).get("decision").asText()).isEqualTo("NEEDS_REVISION");

        MvcResult zip = mvc.perform(get("/api/projects/" + projectId + "/export").header("Authorization", token))
                .andExpect(request().asyncStarted()).andReturn();
        byte[] bytes = mvc.perform(asyncDispatch(zip)).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
        List<String> entries = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(bytes))) {
            ZipEntry e;
            while ((e = in.getNextEntry()) != null) entries.add(e.getName());
        }
        assertThat(entries).contains("generated-application/README.md", "generated-application/docs/review-report.md",
                "generated-application/database/V1__init.sql");
        assertThat(UUID.fromString(projectId)).isNotNull();
    }
}
