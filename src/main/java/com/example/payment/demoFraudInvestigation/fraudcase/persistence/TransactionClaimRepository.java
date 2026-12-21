package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransactionClaimRepository extends JpaRepository<TransactionClaimEntity, Long> {
    List<TransactionClaimEntity> findByCaseIdOrderByClaimIdAsc(String caseId);
}
