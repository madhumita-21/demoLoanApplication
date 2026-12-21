package com.example.payment.demoFraudInvestigation.fraudcase.config;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("capstone")
public record CapstoneProperties(
        @DefaultValue("rules") String processorMode,
        @DefaultValue("true") boolean humanReviewRequired,
        @DefaultValue Retrieval retrieval,
        @DefaultValue Knowledge knowledge,
        @DefaultValue Tools tools,
        @DefaultValue Llm llm,
        @DefaultValue Memory memory,
        @DefaultValue Rules rules,
        @DefaultValue Sla sla,
        @DefaultValue Safety safety) {

    public record Retrieval(@DefaultValue("4") int topK, @DefaultValue("0.20") double similarityThreshold,
                            @DefaultValue("local-hashing-bow-v1") String embeddingModel,
                            @DefaultValue("512") int embeddingDimensions) {}

    public record Knowledge(@DefaultValue("true") boolean ingestOnStartup,
                            @DefaultValue("classpath:knowledge/*.md") String location) {}

    public record Tools(@DefaultValue("training-v1") String deterministicSeed, @DefaultValue("2000") long timeoutMs) {}

    public record Llm(@DefaultValue("2") int maxAttempts, @DefaultValue("v1") String promptVersion,
                      @DefaultValue("unknown") String modelLabel) {}

    public record Memory(@DefaultValue("20") int windowSize, @DefaultValue("24h") Duration retention) {}

    public record Rules(@DefaultValue("2") int minHighSeveritySources,
                        @DefaultValue({"R01-MISSING-EVIDENCE", "R02-NO-POLICY", "R07-CONTRADICTION", "R03-DUPLICATE",
                                "R04-MERCHANT-DISPUTE", "R06-CUSTOMER-QUERY", "R05-FRAUD-SIGNALS"}) List<String> priority) {}

    public record Sla(@DefaultValue Map<String, Integer> hours, @DefaultValue("0.5") double highRiskMultiplier) {}

    public record Safety(@DefaultValue("false") boolean allowFinancialActions,
                         @DefaultValue("false") boolean allowCustomerContact) {}

    public static CapstoneProperties defaults() {
        return new CapstoneProperties("rules", true, new Retrieval(4, 0.20, "local-hashing-bow-v1", 512),
                new Knowledge(true, "classpath:knowledge/*.md"), new Tools("training-v1", 2000),
                new Llm(2, "v1", "test-model"), new Memory(20, Duration.ofHours(24)),
                new Rules(2, List.of("R01-MISSING-EVIDENCE", "R02-NO-POLICY", "R07-CONTRADICTION", "R03-DUPLICATE",
                        "R04-MERCHANT-DISPUTE", "R06-CUSTOMER-QUERY", "R05-FRAUD-SIGNALS")),
                new Sla(Map.of("FRAUD_INVESTIGATION", 24, "MERCHANT_DISPUTE", 72, "PAYMENT_OPERATIONS", 48,
                        "SERVICE_RESOLUTION", 120, "MANUAL_REVIEW", 48), 0.5),
                new Safety(false, false));
    }
}
