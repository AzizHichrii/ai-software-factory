-- Vector search for the RAG knowledge base.
-- The dimension must match the embedding model (aif.rag.dimensions, default 768).
CREATE EXTENSION IF NOT EXISTS vector;

CREATE TABLE document_chunks (
    id          UUID PRIMARY KEY,
    document_id UUID    NOT NULL REFERENCES knowledge_documents(id) ON DELETE CASCADE,
    chunk_index INTEGER NOT NULL,
    content     TEXT    NOT NULL,
    metadata    TEXT,
    embedding   vector(768) NOT NULL,
    CONSTRAINT uq_chunk UNIQUE (document_id, chunk_index)
);

CREATE INDEX idx_chunks_embedding ON document_chunks USING hnsw (embedding vector_cosine_ops);
