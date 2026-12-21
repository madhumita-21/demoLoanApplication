package com.example.payment.demoFraudInvestigation.fraudcase.api;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public final class ApiModels {
    private ApiModels() {}

    public record ReviewRequest(@NotNull Disposition disposition, Route finalRoute,
                                @NotBlank @Size(max = 1000) String reason,
                                @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{2,40}$", message = "must be a masked reviewer id") String reviewer) {}

    public record ReasonRequest(@NotBlank @Size(max = 1000) String reason,
                                @NotBlank @Pattern(regexp = "^[A-Za-z0-9._-]{2,40}$", message = "must be a masked reviewer id") String actor) {}

    public record ChatRequest(@NotBlank @Size(max = 1000) String question) {}

    public record ChatResponse(String caseId, String answer, String mode, boolean modelUsed) {}

    public record DocumentPayload(@NotBlank String source, @NotBlank String content) {}

    public record IngestRequest(List<DocumentPayload> documents, Boolean rebuild) {}

    public record CaseSummary(String caseId, CaseState state, CaseChannel channel, String customerRef, AccountAgeBand accountAgeBand,
                              Boolean customerPresent, Instant reportedAt, String statement, ClaimInput claim, List<String> attachmentsMetadata,
                              Instant createdAt, Instant updatedAt) {}

    public record TransactionView(String transactionId, Instant timestamp, BigDecimal amount, Currency currency, String merchant,
                                  TransactionChannel channel, TransactionStatus status) {}

    public record EvidenceView(Long evidenceId, Long recommendationId, String type, String value, Severity severity, String source, Instant observedAt) {}

    public record ChunkView(String chunkId, String source, String documentId, String version, String section, double score, String text) {}

    public record RecommendationView(Long recommendationId, Instant createdAt, FraudCaseRecommendation recommendation, List<String> plan,
                                     String schemaStatus, String runConfig, List<ChunkView> retrievedChunks) {}

    public record ToolTraceView(String traceId, String toolName, String requestHash, String status, long durationMs, String resultSummary, Instant createdAt) {}

    public record AuditEventView(String eventId, String eventType, String actorType, Instant timestamp, String payloadHash, String detail) {}

    public record ReviewView(Long reviewId, Long recommendationId, Disposition disposition, Route finalRoute, String reason, String reviewer, Instant reviewedAt) {}

    public record CaseView(CaseSummary summary, List<TransactionView> transactions, List<EvidenceView> evidence, RecommendationView recommendation,
                           List<Long> recommendationHistory, List<ToolTraceView> toolTrace, List<ReviewView> reviews, List<AuditEventView> audit,
                           List<String> blockedActions) {}

    public record ApiError(String code, String message, List<String> details, Instant timestamp) {}
}
