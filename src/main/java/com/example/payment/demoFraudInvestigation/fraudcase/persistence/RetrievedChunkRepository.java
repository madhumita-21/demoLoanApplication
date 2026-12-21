package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RetrievedChunkRepository extends JpaRepository<RetrievedChunkEntity, Long> {
    List<RetrievedChunkEntity> findByRecommendationId(Long recommendationId);
}
