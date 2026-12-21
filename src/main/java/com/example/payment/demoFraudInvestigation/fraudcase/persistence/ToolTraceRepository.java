package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ToolTraceRepository extends JpaRepository<ToolTraceEntity, Long> {
    List<ToolTraceEntity> findByCaseIdOrderByTraceIdAsc(String caseId);
}
