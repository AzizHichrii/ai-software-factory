package com.company.aifactory.rag;

import com.company.aifactory.audit.AuditService;
import com.company.aifactory.exception.ApiException;
import com.company.aifactory.execution.AiServiceClient;
import com.company.aifactory.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/knowledge")
public class KnowledgeController {

    public record DocumentResponse(UUID id, String name, String type, boolean shared, int version, String status,
                                   int chunkCount, String errorMessage, Instant createdAt, boolean mine) {
        static DocumentResponse from(KnowledgeDocument d) {
            return new DocumentResponse(d.getId(), d.getName(), d.getDocumentType(), d.isShared(), d.getDocVersion(),
                    d.getProcessingStatus().name(), d.getChunkCount(), d.getErrorMessage(), d.getCreatedAt(),
                    d.getOwnerId().equals(CurrentUser.id()));
        }
    }

    public record SearchRequest(@NotBlank String query, Integer k) {}

    public record EvaluationQuery(@NotBlank String question, @NotEmpty List<UUID> expectedDocumentIds) {}

    public record EvaluationRequest(@NotEmpty List<@Valid EvaluationQuery> queries, Integer k) {}

    private final RagService rag;
    private final KnowledgeDocumentRepository documents;
    private final AiServiceClient aiService;
    private final AuditService audit;

    public KnowledgeController(RagService rag, KnowledgeDocumentRepository documents, AiServiceClient aiService,
                               AuditService audit) {
        this.rag = rag;
        this.documents = documents;
        this.aiService = aiService;
        this.audit = audit;
    }

    @PostMapping(value = "/documents", consumes = "multipart/form-data")
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentResponse upload(@RequestParam("file") MultipartFile file,
                                   @RequestParam(defaultValue = "false") boolean shared) throws IOException {
        boolean share = shared && CurrentUser.isAdmin();
        KnowledgeDocument d = rag.upload(CurrentUser.id(), file.getOriginalFilename(), file.getBytes(), share);
        audit.record(CurrentUser.id(), "DOCUMENT_UPLOADED", "DOCUMENT", d.getId(), d.getName());
        return DocumentResponse.from(d);
    }

    @GetMapping("/documents")
    public List<DocumentResponse> list() {
        return documents.visibleTo(CurrentUser.id()).stream().map(DocumentResponse::from).toList();
    }

    @GetMapping("/documents/{id}")
    public DocumentResponse get(@PathVariable UUID id) {
        return DocumentResponse.from(readable(id));
    }

    @DeleteMapping("/documents/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) throws IOException {
        KnowledgeDocument d = writable(id);
        documents.delete(d);
        Files.deleteIfExists(Path.of(d.getSourcePath()));
        audit.record(CurrentUser.id(), "DOCUMENT_DELETED", "DOCUMENT", id, d.getName());
    }

    @PostMapping("/documents/{id}/reindex")
    public DocumentResponse reindex(@PathVariable UUID id) {
        return DocumentResponse.from(rag.reindex(writable(id)));
    }

    @PostMapping("/search")
    public List<ChunkStore.ScoredChunk> search(@Valid @RequestBody SearchRequest request) {
        return rag.search(CurrentUser.id(), request.query(), request.k() == null ? 4 : request.k());
    }

    /** Retrieval quality on a labelled question set: Precision@K, Recall@K, MRR (computed by the Python service). */
    @PostMapping("/evaluate")
    public Map<String, Object> evaluate(@Valid @RequestBody EvaluationRequest request) {
        int k = request.k() == null ? 4 : request.k();
        List<Map<String, Object>> queries = new ArrayList<>();
        for (EvaluationQuery q : request.queries()) {
            List<String> retrieved = new ArrayList<>();
            for (ChunkStore.ScoredChunk c : rag.search(CurrentUser.id(), q.question(), k * 3)) {
                String doc = c.documentId().toString();
                if (!retrieved.contains(doc)) retrieved.add(doc);
            }
            queries.add(Map.of("question", q.question(),
                    "expected", q.expectedDocumentIds().stream().map(UUID::toString).toList(),
                    "retrieved", retrieved.subList(0, Math.min(k, retrieved.size()))));
        }
        return aiService.evaluate(queries, k);
    }

    /** Imports the starter conventions shipped with the platform as shared documents (admin). */
    @PostMapping("/seed")
    public List<DocumentResponse> seed() throws IOException {
        if (!CurrentUser.isAdmin()) throw ApiException.forbidden();
        List<DocumentResponse> created = new ArrayList<>();
        for (Resource r : new PathMatchingResourcePatternResolver().getResources("classpath*:knowledge/*.md")) {
            String name = r.getFilename();
            if (name == null || documents.existsByNameAndSharedTrue(name)) continue;
            created.add(DocumentResponse.from(rag.upload(CurrentUser.id(), name, r.getContentAsByteArray(), true)));
        }
        return created;
    }

    private KnowledgeDocument readable(UUID id) {
        KnowledgeDocument d = documents.findById(id).orElseThrow(() -> ApiException.notFound("Document"));
        if (!d.isShared() && !d.getOwnerId().equals(CurrentUser.id()) && !CurrentUser.isAdmin()) {
            throw ApiException.notFound("Document");
        }
        return d;
    }

    private KnowledgeDocument writable(UUID id) {
        KnowledgeDocument d = readable(id);
        if (!d.getOwnerId().equals(CurrentUser.id()) && !CurrentUser.isAdmin()) throw ApiException.forbidden();
        return d;
    }
}
