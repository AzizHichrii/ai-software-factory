package com.company.aifactory.artifact;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ArtifactRepository extends JpaRepository<Artifact, UUID> {
    List<Artifact> findByProjectIdAndVersionOrderByRelativePathAsc(UUID projectId, int version);

    @Query("select coalesce(max(a.version), 0) from Artifact a where a.projectId = :projectId")
    int maxVersion(UUID projectId);

    Optional<Artifact> findByProjectIdAndRelativePathAndVersion(UUID projectId, String relativePath, int version);
}
