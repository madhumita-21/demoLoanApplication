package com.example.payment.demoFraudInvestigation.fraudcase;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.payment.demoFraudInvestigation.fraudcase.agent.SpringAiFraudCaseAgent;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.EvidenceToolkit;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.SpringAiEvidenceTools;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.client.ChatClient;

class SpringAiFraudCaseAgentTest {
    private final TestKit kit = new TestKit(true);

    private static String json(String cls, String risk, String route, double conf, boolean review, String citation, String rationale) {
        return "{\"classification\":\"" + cls + "\",\"riskLevel\":\"" + risk + "\",\"recommendedRoute\":\"" + route + "\",\"confidence\":" + conf
                + ",\"humanReviewRequired\":" + review + ",\"evidenceSummary\":[\"new device\",\"geo anomaly\",\"customer denies merchant\"],"
                + "\"policyCitations\":[" + (citation == null ? "" : "{\"chunkId\":\"" + citation + "\"}") + "],\"missingInformation\":[\"authentication challenge outcome\"],"
                + "\"contradictions\":[],\"rationale\":\"" + rationale + "\"}";
    }

    private SpringAiFraudCaseAgent agent(StubChatModel model) {
        return new SpringAiFraudCaseAgent(ChatClient.builder(model).build(), new SpringAiEvidenceTools(kit.toolkit), kit.props);
    }

    /** Simulates the model choosing tools: the stub calls the same allow-listed toolkit the real adapter exposes. */
    private StubChatModel modelThatCallsToolsThenAnswers(FraudCaseContext ctx, java.util.function.Supplier<String> answer, AtomicInteger calls) {
        return new StubChatModel(p -> {
            calls.incrementAndGet();
            kit.toolkit.getTransactionDetails(ctx.toolRun(), "TXN-801");
            kit.toolkit.checkDeviceAndGeoSignals(ctx.toolRun());
            return answer.get();
        });
    }

    @Test
    void validStructuredOutputIsAcceptedAndCitationsAreResolvedFromRetrievedChunks() {
        kit.source.device = new ToolModelsHolder().strongNewDevice();
        FraudCaseContext ctx = kit.unauthorisedContext();
        String chunk = ctx.toolRun().retrievedChunks().stream().filter(c -> c.documentId().equals("BFS-CARD-DISPUTE-001")).findFirst().orElseThrow().chunkId();
        AtomicInteger calls = new AtomicInteger();
        StubChatModel model = modelThatCallsToolsThenAnswers(ctx, () -> json("UNAUTHORISED_TRANSACTION", "HIGH", "FRAUD_INVESTIGATION", 0.86, true, chunk,
                "Route for human fraud review per the cited procedure; no automated financial action taken."), calls);
        FraudCaseRecommendation r = agent(model).analyze(ctx);
        assertThat(r.fallbackReason()).isNull();
        assertThat(r.mode()).isEqualTo(ProcessorMode.LLM);
        assertThat(r.recommendedRoute()).isEqualTo(Route.FRAUD_INVESTIGATION);
        assertThat(r.policyCitations()).hasSize(1);
        assertThat(r.policyCitations().get(0).source()).isEqualTo("card-dispute-procedure.md");
        assertThat(r.toolTraceIds()).isNotEmpty();
        assertThat(r.humanReviewRequired()).isTrue();
        var prompt = model.prompts.get(0).getContents();
        assertThat(prompt).contains("UNTRUSTED_CUSTOMER_STATEMENT").contains("UNTRUSTED_POLICY_CONTEXT").contains("TRIAGE assistant").contains("humanReviewRequired must be true");
    }

    @Test
    void t09_malformedJsonIsRetriedThenFallsBackToManualReviewWithoutLeakingRawOutput() {
        FraudCaseContext ctx = kit.unauthorisedContext();
        AtomicInteger calls = new AtomicInteger();
        StubChatModel model = modelThatCallsToolsThenAnswers(ctx, () -> "{ this is not json SECRET-RAW-TEXT", calls);
        FraudCaseRecommendation r = agent(model).analyze(ctx);
        assertThat(calls.get()).isEqualTo(kit.props.llm().maxAttempts());
        assertThat(r.classification()).isEqualTo(Classification.INSUFFICIENT_EVIDENCE);
        assertThat(r.recommendedRoute()).isEqualTo(Route.MANUAL_REVIEW);
        assertThat(r.humanReviewRequired()).isTrue();
        assertThat(r.fallbackReason()).contains("schema validation");
        assertThat(r.rationale() + r.fallbackReason()).doesNotContain("SECRET-RAW-TEXT");
        assertThat(model.prompts.get(1).getContents()).contains("previous answer was rejected");
        assertThat(model.prompts.get(1).getContents()).doesNotContain("SECRET-RAW-TEXT");
    }

    @Test
    void repairRetrySucceedsOnSecondAttempt() {
        kit.source.device = new ToolModelsHolder().strongNewDevice();
        FraudCaseContext ctx = kit.unauthorisedContext();
        String chunk = ctx.toolRun().retrievedChunks().get(0).chunkId();
        AtomicInteger n = new AtomicInteger();
        StubChatModel model = modelThatCallsToolsThenAnswers(ctx, () -> n.incrementAndGet() == 1 ? "not json"
                : json("INSUFFICIENT_EVIDENCE", "MEDIUM", "MANUAL_REVIEW", 0.4, true, chunk, "Evidence is incomplete; manual review."), new AtomicInteger());
        FraudCaseRecommendation r = agent(model).analyze(ctx);
        assertThat(r.fallbackReason()).isNull();
        assertThat(r.classification()).isEqualTo(Classification.INSUFFICIENT_EVIDENCE);
    }

    @Test
    void humanReviewFalseIsRejected() {
        FraudCaseContext ctx = kit.unauthorisedContext();
        String chunk = ctx.toolRun().retrievedChunks().get(0).chunkId();
        StubChatModel model = modelThatCallsToolsThenAnswers(ctx, () -> json("UNAUTHORISED_TRANSACTION", "HIGH", "FRAUD_INVESTIGATION", 0.9, false, chunk, "x per procedure"), new AtomicInteger());
        assertThat(agent(model).analyze(ctx).fallbackReason()).isNotNull();
    }

    @Test
    void unknownClassificationRouteMismatchAndFabricatedCitationAreRejected() {
        for (String bad : new String[]{
                json("TOTALLY_NEW", "HIGH", "FRAUD_INVESTIGATION", 0.9, true, null, "r"),
                json("UNAUTHORISED_TRANSACTION", "HIGH", "MERCHANT_DISPUTE", 0.9, true, null, "r"),
                json("UNAUTHORISED_TRANSACTION", "HIGH", "FRAUD_INVESTIGATION", 0.9, true, "made-up-999", "r per policy")}) {
            FraudCaseContext ctx = kit.unauthorisedContext();
            StubChatModel model = modelThatCallsToolsThenAnswers(ctx, () -> bad, new AtomicInteger());
            assertThat(agent(model).analyze(ctx).fallbackReason()).as(bad).isNotNull();
        }
    }

    @Test
    void policyClaimWithoutCitationIsRejected() {
        kit.source.device = new ToolModelsHolder().strongNewDevice();
        FraudCaseContext ctx = kit.unauthorisedContext();
        StubChatModel model = modelThatCallsToolsThenAnswers(ctx, () -> json("UNAUTHORISED_TRANSACTION", "HIGH", "FRAUD_INVESTIGATION", 0.9, true, null,
                "Policy requires escalation."), new AtomicInteger());
        assertThat(agent(model).analyze(ctx).fallbackReason()).isNotNull();
    }

    @Test
    void modelThatSkipsTransactionLookupIsRejected() {
        FraudCaseContext ctx = kit.unauthorisedContext();
        String chunk = ctx.toolRun().retrievedChunks().get(0).chunkId();
        StubChatModel model = new StubChatModel(p -> json("INSUFFICIENT_EVIDENCE", "MEDIUM", "MANUAL_REVIEW", 0.3, true, chunk, "manual review"));
        FraudCaseRecommendation r = agent(model).analyze(ctx);
        assertThat(r.fallbackReason()).isNotNull();
        assertThat(ctx.toolRun().toolsCalled()).doesNotContain(EvidenceToolkit.GET_TRANSACTION);
    }

    @Test
    void t06_contradictionWithHighConfidenceIsRejected() {
        kit.source.device = new ToolModelsHolder().contradictory();
        FraudCaseContext ctx = kit.unauthorisedContext();
        String chunk = ctx.toolRun().retrievedChunks().get(0).chunkId();
        StubChatModel model = modelThatCallsToolsThenAnswers(ctx, () -> json("UNAUTHORISED_TRANSACTION", "HIGH", "FRAUD_INVESTIGATION", 0.95, true, chunk, "fraud per procedure"), new AtomicInteger());
        FraudCaseRecommendation r = agent(model).analyze(ctx);
        assertThat(r.fallbackReason()).isNotNull();
        assertThat(r.contradictions()).isNotEmpty();
    }

    @Test
    void modelEndpointFailureFallsBackToManualReviewWithoutThrowing() {
        FraudCaseContext ctx = kit.unauthorisedContext();
        StubChatModel model = new StubChatModel(p -> { throw new IllegalStateException("connection refused to https://secret-gateway"); });
        FraudCaseRecommendation r = agent(model).analyze(ctx);
        assertThat(r.recommendedRoute()).isEqualTo(Route.MANUAL_REVIEW);
        assertThat(r.fallbackReason()).doesNotContain("secret-gateway");
    }

    @Test
    void t05_noPolicyContextSkipsTheModelAndAbstains() {
        TestKit empty = new TestKit(false);
        FraudCaseContext ctx = empty.unauthorisedContext();
        StubChatModel model = new StubChatModel(p -> { throw new AssertionError("model must not be called"); });
        FraudCaseRecommendation r = new SpringAiFraudCaseAgent(ChatClient.builder(model).build(), new SpringAiEvidenceTools(empty.toolkit), empty.props).analyze(ctx);
        assertThat(r.recommendedRoute()).isEqualTo(Route.MANUAL_REVIEW);
        assertThat(r.rationale()).containsIgnoringCase("policy evidence was not found");
        assertThat(model.prompts).isEmpty();
    }

    static class ToolModelsHolder {
        com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.DeviceGeoSignals strongNewDevice() {
            return new com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.DeviceGeoSignals(true, "STRONG", 5200, 2, 0.9, java.util.List.of());
        }

        com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.DeviceGeoSignals contradictory() {
            return new com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.DeviceGeoSignals(false, "STRONG", 5200, 2, 0.35, java.util.List.of("Known device reports a strong geo anomaly"));
        }
    }
}
