package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RecommendationRepository extends JpaRepository<RecommendationEntity, Long> {
    List<RecommendationEntity> findByCaseIdOrderByRecommendationIdAsc(String caseId);
    Optional<RecommendationEntity> findFirstByCaseIdOrderByRecommendationIdDesc(String caseId);
}
