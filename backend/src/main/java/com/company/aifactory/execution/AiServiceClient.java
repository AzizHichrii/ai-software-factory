package com.company.aifactory.execution;

import com.company.aifactory.config.AppProperties;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

import java.util.List;
import java.util.Map;

/** Internal REST client for the Python FastAPI service (document extraction, code analysis, evaluation). */
@Component
public class AiServiceClient {

    public record Chunk(int index, String content, String section, Integer page) {}

    public record ExtractionResult(int textLength, List<Chunk> chunks) {}

    public record Finding(String severity, String rule, String path, Integer line, String message) {}

    public record AnalysisResult(List<Finding> findings, Map<String, Object> metrics) {}

    private final RestClient client;

    public AiServiceClient(AppProperties properties) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5_000);
        factory.setReadTimeout(120_000);
        this.client = RestClient.builder()
                .baseUrl(properties.aiService().url())
                .defaultHeader("X-Internal-Token", properties.aiService().token())
                .requestFactory(factory)
                .build();
    }

    public ExtractionResult extract(String filename, byte[] bytes, int chunkSize, int overlap) {
        MultiValueMap<String, Object> form = new LinkedMultiValueMap<>();
        form.add("file", new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        });
        form.add("chunk_size", String.valueOf(chunkSize));
        form.add("chunk_overlap", String.valueOf(overlap));
        return client.post().uri("/internal/document-extraction")
                .contentType(MediaType.MULTIPART_FORM_DATA).body(form)
                .retrieve().body(ExtractionResult.class);
    }

    public AnalysisResult analyzeCode(Map<String, String> files) {
        return client.post().uri("/internal/code-analysis").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("files", files)).retrieve().body(AnalysisResult.class);
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> evaluate(List<Map<String, Object>> queries, int k) {
        return client.post().uri("/internal/evaluation").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("queries", queries, "k", k)).retrieve().body(Map.class);
    }
}
