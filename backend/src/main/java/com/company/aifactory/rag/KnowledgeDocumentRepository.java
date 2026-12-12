package com.company.aifactory.rag;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.UUID;

public interface KnowledgeDocumentRepository extends JpaRepository<KnowledgeDocument, UUID> {
    @Query("select d from KnowledgeDocument d where d.ownerId = :owner or d.shared = true order by d.createdAt desc")
    List<KnowledgeDocument> visibleTo(UUID owner);

    boolean existsByNameAndSharedTrue(String name);
}
