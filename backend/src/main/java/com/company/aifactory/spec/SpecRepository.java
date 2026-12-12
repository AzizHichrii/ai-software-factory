package com.company.aifactory.spec;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.NoRepositoryBean;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@NoRepositoryBean
public interface SpecRepository<T extends SpecDocument> extends JpaRepository<T, UUID> {
    List<T> findByProjectIdOrderByVersionDesc(UUID projectId);

    Optional<T> findFirstByProjectIdOrderByVersionDesc(UUID projectId);

    Optional<T> findFirstByProjectIdAndStatusOrderByVersionDesc(UUID projectId, SpecDocument.Status status);
}
