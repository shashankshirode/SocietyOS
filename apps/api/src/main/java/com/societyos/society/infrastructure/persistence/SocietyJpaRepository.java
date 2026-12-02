package com.societyos.society.infrastructure.persistence;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface SocietyJpaRepository extends JpaRepository<SocietyEntity, UUID> {

    Optional<SocietyEntity> findBySlug(String slug);

    @Query("""
        SELECT s FROM SocietyEntity s
        WHERE s.publiclyDiscoverable = true
        AND s.status = 'ACTIVE'
        AND (:query IS NULL OR :query = ''
            OR lower(s.name) LIKE lower(concat('%', :query, '%'))
            OR lower(s.city) LIKE lower(concat('%', :query, '%'))
            OR lower(s.state) LIKE lower(concat('%', :query, '%')))
        ORDER BY s.name ASC
        """)
    Page<SocietyEntity> searchPublicSocieties(@Param("query") String query, Pageable pageable);
}
