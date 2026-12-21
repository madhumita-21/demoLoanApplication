package com.example.payment.demoFraudInvestigation.fraudcase.domain;

import java.util.List;

public record FraudCaseRecommendation(
        String caseId,
        ProcessorMode mode,
        Classification classification,
        RiskLevel riskLevel,
        Route recommendedRoute,
        double confidence,
        boolean humanReviewRequired,
        List<String> evidenceSummary,
        List<PolicyCitation> policyCitations,
        List<String> missingInformation,
        List<String> contradictions,
        List<String> rulesFired,
        List<String> inputFacts,
        List<String> toolTraceIds,
        String rationale,
        String fallbackReason) {
}
