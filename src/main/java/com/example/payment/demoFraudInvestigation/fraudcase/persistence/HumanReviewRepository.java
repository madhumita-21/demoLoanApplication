package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HumanReviewRepository extends JpaRepository<HumanReviewEntity, Long> {
    List<HumanReviewEntity> findByCaseIdOrderByReviewIdAsc(String caseId);
}
