package com.example.payment.demoFraudInvestigation.fraudcase.domain;

import java.time.Instant;
import java.util.List;

public record FraudCaseContext(
        String caseId,
        String customerRef,
        AccountAgeBand accountAgeBand,
        CaseChannel channel,
        Instant reportedAt,
        String statement,
        List<TransactionInput> transactions,
        ClaimInput claim,
        List<String> plan,
        PolicyRetrieval policy,
        ToolRun toolRun) {
}
