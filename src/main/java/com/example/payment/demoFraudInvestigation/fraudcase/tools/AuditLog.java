package com.example.payment.demoFraudInvestigation.fraudcase.tools;

import com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.AuditReceipt;

/** Append-only audit port. */
public interface AuditLog {
    AuditReceipt append(String caseId, String eventType, String actorType, String payload);
}
