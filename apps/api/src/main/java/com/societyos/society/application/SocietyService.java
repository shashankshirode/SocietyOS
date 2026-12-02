package com.societyos.society.application;

import com.societyos.shared.api.PageResponse;
import com.societyos.society.api.response.PublicSocietyResponse;
import com.societyos.society.domain.SocietyRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true, isolation = Isolation.READ_COMMITTED)
public class SocietyService {

    private static final int MAX_PAGE_SIZE = 50;

    private final SocietyRepository societyRepository;

    public SocietyService(SocietyRepository societyRepository) {
        this.societyRepository = societyRepository;
    }

    public PageResponse<PublicSocietyResponse> searchPublicSocieties(String query, int page, int size) {
        int boundedSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        int boundedPage = Math.max(page, 0);
        String effectiveQuery = (query == null || query.isBlank()) ? null : query.trim();

        var pageable = PageRequest.of(boundedPage, boundedSize, Sort.by("name").ascending());
        var domainPage = societyRepository.searchPublicSocieties(effectiveQuery, pageable);
        return PageResponse.of(domainPage.map(PublicSocietyResponse::from));
    }
}
