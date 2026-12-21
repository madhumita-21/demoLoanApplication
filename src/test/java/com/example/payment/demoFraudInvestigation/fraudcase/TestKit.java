package com.example.payment.demoFraudInvestigation.fraudcase;

import com.example.payment.demoFraudInvestigation.fraudcase.agent.RulesFraudCaseAgent;
import com.example.payment.demoFraudInvestigation.fraudcase.application.InvestigationPlanner;
import com.example.payment.demoFraudInvestigation.fraudcase.config.CapstoneProperties;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import com.example.payment.demoFraudInvestigation.fraudcase.knowledge.HashingEmbeddingModel;
import com.example.payment.demoFraudInvestigation.fraudcase.knowledge.PolicyKnowledgeService;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.*;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.*;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

/** Shared deterministic fixtures: no database, no model, no network. */
public final class TestKit {
    public static final Clock CLOCK = Clock.fixed(Instant.parse("2026-03-01T10:00:00Z"), ZoneOffset.UTC);
    public final CapstoneProperties props = CapstoneProperties.defaults();
    public final PolicyKnowledgeService knowledge = new PolicyKnowledgeService(new HashingEmbeddingModel(512), props.retrieval(), CLOCK);
    public final List<String> traceLog = new ArrayList<>();
    public final List<String> auditLog = new ArrayList<>();
    public final StubSource source = new StubSource();
    public final EvidenceToolkit toolkit;

    public TestKit(boolean loadKnowledge) {
        if (loadKnowledge) knowledge.rebuild(props.knowledge().location());
        TraceSink sink = (caseId, tool, hash, status, ms, summary) -> {
            traceLog.add(tool + ":" + status);
            return "tool-" + traceLog.size();
        };
        AuditLog audit = (caseId, type, actor, payload) -> {
            auditLog.add(type);
            return new AuditReceipt("evt-" + auditLog.size(), CLOCK.instant());
        };
        toolkit = new EvidenceToolkit(source, knowledge, sink, audit, props, CLOCK);
    }

    public RulesFraudCaseAgent rules() {
        return new RulesFraudCaseAgent(toolkit, props);
    }

    public static TransactionInput txn(String id, String amount, String merchant, TransactionStatus status) {
        return new TransactionInput(id, Instant.parse("2026-02-28T12:00:00Z"), new BigDecimal(amount), Currency.USD, merchant, TransactionChannel.ECOMMERCE, status);
    }

    public static ClaimInput claim(boolean recognises, ClaimedIssue issue) {
        return new ClaimInput(recognises, true, issue, ContactOutcome.NOT_ATTEMPTED, null, true);
    }

    public FraudCaseContext context(String caseId, ClaimInput claim, List<TransactionInput> txns) {
        ToolRun run = new ToolRun(caseId, "CUST-TEST1", AccountAgeBand.OVER_2_YEARS, CLOCK.instant(), txns);
        var pr = toolkit.retrievePolicyEvidence(run, InvestigationPlanner.policyQuery(claim));
        PolicyRetrieval policy = new PolicyRetrieval("q", props.retrieval().similarityThreshold(), props.retrieval().topK(), pr.ok() ? pr.data().chunks() : List.of());
        return new FraudCaseContext(caseId, "CUST-TEST1", AccountAgeBand.OVER_2_YEARS, CaseChannel.CALL_CENTRE, CLOCK.instant(),
                "I do not recognise these purchases", txns, claim, InvestigationPlanner.plan(claim, txns), policy, run);
    }

    public FraudCaseContext unauthorisedContext() {
        return context("CASE-T", claim(false, ClaimedIssue.UNAUTHORISED), List.of(txn("TXN-801", "249.90", "MRC-STREAM-14", TransactionStatus.POSTED),
                txn("TXN-802", "89.00", "MRC-STREAM-14", TransactionStatus.PENDING)));
    }

    /** Configurable stand-in for the evidence systems. */
    public static class StubSource implements EvidenceSource {
        public boolean transactionUnavailable;
        public boolean transactionNotFound;
        public boolean duplicate;
        public String auth = "CHALLENGE_PASSED";
        public DeviceGeoSignals device = new DeviceGeoSignals(false, "NONE", 4, 3, 0.9, List.of());
        public CustomerRiskSignals customer = new CustomerRiskSignals("OVER_2_YEARS", List.of());
        public MerchantRiskSignals merchant = new MerchantRiskSignals("GROCERY", "LOW", List.of(), Severity.LOW);

        @Override public String name() { return "stub"; }

        @Override
        public TransactionDetails transaction(TransactionInput t, List<TransactionInput> all) {
            if (transactionUnavailable) throw new IllegalStateException("ledger down");
            if (transactionNotFound) return new TransactionDetails(false, t.transactionId(), null, null, null, null, null, null, null, null, false, List.of());
            return new TransactionDetails(true, t.transactionId(), t.status().name(), t.channel().name(), t.timestamp(), t.amount(), t.currency().name(),
                    t.merchant(), auth, "fp", duplicate, List.of("AUTHORISED"));
        }

        @Override public CustomerRiskSignals customer(String ref, AccountAgeBand band) { return customer; }
        @Override public DeviceGeoSignals deviceGeo(String ref) { return device; }
        @Override public MerchantRiskSignals merchant(String ref) { return merchant; }
        @Override public PriorDisputes priorDisputes(String ref) { return new PriorDisputes(0, 0, 0, "none"); }
    }
}
