package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import java.util.List;
import org.springframework.data.repository.Repository;

/** Deliberately exposes append and read only - no update or delete operations. */
public interface AuditEventRepository extends Repository<AuditEventEntity, Long> {
    AuditEventEntity save(AuditEventEntity event);

    List<AuditEventEntity> findByCaseIdOrderByEventIdAsc(String caseId);

    long count();
}
