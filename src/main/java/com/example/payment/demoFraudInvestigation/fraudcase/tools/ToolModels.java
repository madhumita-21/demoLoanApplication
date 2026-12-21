package com.example.payment.demoFraudInvestigation.fraudcase.tools;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.PolicyChunk;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.Severity;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class ToolModels {
    private ToolModels() {}

    public record ToolResult<T>(boolean ok, T data, String error, String traceId, String provenance) {}

    public record TransactionDetails(boolean found, String transactionId, String state, String channel, Instant timestamp,
                                     BigDecimal amount, String currency, String maskedMerchant,
                                     String authenticationOutcome, String fingerprint, boolean duplicateFingerprint,
                                     List<String> timeline) {}

    public record RiskSignal(String code, Severity severity, String description) {}

    public record CustomerRiskSignals(String accountAgeBand, List<RiskSignal> signals) {}

    public record DeviceGeoSignals(boolean newDevice, String geoAnomaly, int distanceKm, int hoursSinceLastKnownActivity,
                                   double confidence, List<String> contradictions) {}

    public record MerchantRiskSignals(String category, String priorDisputeRateBand, List<String> riskFlags,
                                      Severity severity) {}

    public record PriorDisputes(int last30Days, int last90Days, int last365Days, String outcomesSummary) {}

    public record CaseSla(String queue, Instant targetAt, int targetHours, String explanation) {}

    public record PolicyEvidence(String query, double threshold, boolean found, String note, List<PolicyChunk> chunks) {}

    public record AuditReceipt(String eventId, Instant timestamp) {}
}
