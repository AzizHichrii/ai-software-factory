package com.company.aifactory.project;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.UUID;

public interface ProjectRepository extends JpaRepository<Project, UUID> {

    @Query("""
            select p from Project p
            where p.ownerId = :owner
              and (:q is null or lower(p.name) like lower(concat('%', cast(:q as string), '%')))
              and (:status is null or p.status = :status)
            """)
    Page<Project> search(@Param("owner") UUID owner, @Param("q") String q,
                         @Param("status") Project.Status status, Pageable pageable);

    long countByOwnerId(UUID ownerId);

    long countByOwnerIdAndStatus(UUID ownerId, Project.Status status);
}
