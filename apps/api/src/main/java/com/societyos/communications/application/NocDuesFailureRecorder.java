package com.societyos.communications.application;

import com.societyos.communications.infrastructure.NocAndMoveRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Dedicated transactional service bean for persisting {@code BLOCKED_BY_DUES} NOC state
 * in an independent {@link Propagation#REQUIRES_NEW} transaction when approval fails.
 */
@Service
public class NocDuesFailureRecorder {

    private final NocAndMoveRepository repository;

    public NocDuesFailureRecorder(NocAndMoveRepository repository) {
        this.repository = repository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW, isolation = Isolation.READ_COMMITTED)
    public void recordBlockedByDues(UUID nocId, BigDecimal unpaid) {
        repository.updateNocBlockedByDues(nocId, unpaid);
    }
}
