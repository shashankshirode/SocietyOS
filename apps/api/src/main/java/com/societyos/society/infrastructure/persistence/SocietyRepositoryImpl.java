package com.societyos.society.infrastructure.persistence;

import com.societyos.shared.api.DbSupport;
import com.societyos.society.domain.Society;
import com.societyos.society.domain.SocietyRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public class SocietyRepositoryImpl implements SocietyRepository {

    private final SocietyJpaRepository jpaRepository;

    public SocietyRepositoryImpl(SocietyJpaRepository jpaRepository) {
        this.jpaRepository = jpaRepository;
    }

    @Override
    public Page<Society> searchPublicSocieties(String query, Pageable pageable) {
        return jpaRepository.searchPublicSocieties(query, pageable)
                .map(entity -> entity.toDomain());
    }

    @Override
    public Optional<Society> findById(UUID id) {
        return jpaRepository.findById(DbSupport.nonNull(id, "societyId"))
                .map(entity -> entity.toDomain());
    }

    @Override
    public Optional<Society> findBySlug(String slug) {
        return jpaRepository.findBySlug(slug)
                .map(entity -> entity.toDomain());
    }

    @Override
    public Society save(Society society) {
        SocietyEntity entity = DbSupport.nonNull(SocietyEntity.fromDomain(society), "societyEntity");
        SocietyEntity saved = jpaRepository.save(entity);
        return saved.toDomain();
    }
}
