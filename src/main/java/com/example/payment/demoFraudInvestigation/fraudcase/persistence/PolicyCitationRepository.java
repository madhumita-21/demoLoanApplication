package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PolicyCitationRepository extends JpaRepository<PolicyCitationEntity, Long> {
    List<PolicyCitationEntity> findByRecommendationId(Long recommendationId);
}
