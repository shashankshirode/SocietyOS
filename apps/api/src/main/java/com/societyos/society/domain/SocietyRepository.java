package com.societyos.society.domain;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.util.UUID;

public interface SocietyRepository {
    Page<Society> searchPublicSocieties(String query, Pageable pageable);
    Optional<Society> findById(UUID id);
    Optional<Society> findBySlug(String slug);
    Society save(Society society);
}
