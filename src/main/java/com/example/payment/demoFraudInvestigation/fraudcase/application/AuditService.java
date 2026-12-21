package com.example.payment.demoFraudInvestigation.fraudcase.application;

import com.example.payment.demoFraudInvestigation.fraudcase.persistence.AuditEventEntity;
import com.example.payment.demoFraudInvestigation.fraudcase.persistence.AuditEventRepository;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.AuditLog;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.DeterministicEvidenceSource;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.AuditReceipt;
import java.time.Clock;
import java.util.List;

/** Append-only audit trail. There is intentionally no update or delete API. */
public class AuditService implements AuditLog {
    private final AuditEventRepository repository;
    private final Clock clock;

    public AuditService(AuditEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Override
    public AuditReceipt append(String caseId, String eventType, String actorType, String payload) {
        AuditEventEntity e = new AuditEventEntity();
        String p = payload == null ? "" : payload;
        e.caseId = caseId;
        e.eventType = eventType;
        e.actorType = actorType;
        e.timestamp = clock.instant();
        e.payloadHash = DeterministicEvidenceSource.sha256(p);
        e.detail = p.substring(0, Math.min(p.length(), 380));
        AuditEventEntity saved = repository.save(e);
        return new AuditReceipt("evt-" + saved.eventId, saved.timestamp);
    }

    public List<AuditEventEntity> events(String caseId) {
        return repository.findByCaseIdOrderByEventIdAsc(caseId);
    }
}
