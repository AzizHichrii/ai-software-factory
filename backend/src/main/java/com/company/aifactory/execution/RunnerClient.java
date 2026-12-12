package com.company.aifactory.execution;

import com.company.aifactory.config.AppProperties;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/**
 * Client of the isolated runner service. The runner executes untrusted generated code in ephemeral
 * containers (no network, non-root, CPU/memory/time limits); the platform backend never runs it itself.
 */
@Component
public class RunnerClient {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TestCase(String classname, String name, String status, String message) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record TestCounts(int total, int passed, int failed, int skipped, List<TestCase> cases) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RunResult(String status, @JsonProperty("exit_code") Integer exitCode,
                            @JsonProperty("duration_ms") long durationMs, @JsonProperty("timed_out") boolean timedOut,
                            boolean compiled, String log, TestCounts tests, Map<String, Object> coverage) {}

    private final RestClient client;
    private final AppProperties.Runner props;

    public RunnerClient(AppProperties properties) {
        this.props = properties.runner();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout((props.timeoutSeconds() + 60) * 1000);
        this.client = RestClient.builder().baseUrl(props.url())
                .defaultHeader("X-Internal-Token", props.token()).requestFactory(factory).build();
    }

    public boolean enabled() {
        return props.enabled();
    }

    /** kind = "java" (mvn test) or "node" (ng build + spec type-check). */
    public RunResult run(String kind, byte[] zip) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("kind", kind);
        form.add("timeout_seconds", String.valueOf(props.timeoutSeconds()));
        form.add("file", new ByteArrayResource(zip) {
            @Override
            public String getFilename() {
                return "project.zip";
            }
        });
        return client.post().uri("/run").contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                .retrieve().body(RunResult.class);
    }
}
