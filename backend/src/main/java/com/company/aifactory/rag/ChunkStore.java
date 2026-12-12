package com.company.aifactory.rag;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/** pgvector access through plain JDBC (the vector type is not mapped by JPA). */
@Repository
public class ChunkStore {

    public record ScoredChunk(UUID id, UUID documentId, String documentName, int chunkIndex, String content,
                              String metadata, double score) {}

    private final JdbcTemplate jdbc;

    public ChunkStore(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(UUID documentId, int index, String content, String metadata, float[] embedding) {
        jdbc.update("INSERT INTO document_chunks (id, document_id, chunk_index, content, metadata, embedding) "
                        + "VALUES (?, ?, ?, ?, ?, ?::vector)",
                UUID.randomUUID(), documentId, index, content, metadata, EmbeddingService.toLiteral(embedding));
    }

    public void deleteForDocument(UUID documentId) {
        jdbc.update("DELETE FROM document_chunks WHERE document_id = ?", documentId);
    }

    /** Cosine search restricted to documents the user may read (own or shared) and fully indexed. */
    public List<ScoredChunk> search(UUID userId, float[] query, int k) {
        String literal = EmbeddingService.toLiteral(query);
        return jdbc.query("""
                        SELECT c.id, c.document_id, d.name, c.chunk_index, c.content, c.metadata,
                               1 - (c.embedding <=> ?::vector) AS score
                        FROM document_chunks c JOIN knowledge_documents d ON d.id = c.document_id
                        WHERE d.processing_status = 'INDEXED' AND (d.owner_id = ? OR d.shared = TRUE)
                        ORDER BY c.embedding <=> ?::vector
                        LIMIT ?""",
                (rs, i) -> new ScoredChunk(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getString(3),
                        rs.getInt(4), rs.getString(5), rs.getString(6), rs.getDouble(7)),
                literal, userId, literal, k);
    }
}
