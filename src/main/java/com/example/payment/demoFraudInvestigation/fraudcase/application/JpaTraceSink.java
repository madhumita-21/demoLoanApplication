package com.example.payment.demoFraudInvestigation.fraudcase.application;

import com.example.payment.demoFraudInvestigation.fraudcase.persistence.ToolTraceEntity;
import com.example.payment.demoFraudInvestigation.fraudcase.persistence.ToolTraceRepository;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.AuditLog;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.TraceSink;
import java.time.Clock;

public class JpaTraceSink implements TraceSink {
    private final ToolTraceRepository repository;
    private final AuditLog audit;
    private final Clock clock;

    public JpaTraceSink(ToolTraceRepository repository, AuditLog audit, Clock clock) {
        this.repository = repository;
        this.audit = audit;
        this.clock = clock;
    }

    @Override
    public String record(String caseId, String toolName, String requestHash, String status, long durationMs, String resultSummary) {
        ToolTraceEntity t = new ToolTraceEntity();
        t.caseId = caseId;
        t.toolName = toolName;
        t.requestHash = requestHash;
        t.status = status;
        t.durationMs = durationMs;
        t.resultSummary = resultSummary == null ? null : resultSummary.substring(0, Math.min(resultSummary.length(), 590));
        t.createdAt = clock.instant();
        String id = "tool-" + repository.save(t).traceId;
        audit.append(caseId, "TOOL_CALLED", "AGENT", id + " " + toolName + " " + status + " requestHash=" + requestHash);
        return id;
    }
}
