package com.example.payment.demoFraudInvestigation.fraudcase.agent;

import com.example.payment.demoFraudInvestigation.fraudcase.application.FraudCaseProcessor;
import com.example.payment.demoFraudInvestigation.fraudcase.application.InvestigationPlanner;
import com.example.payment.demoFraudInvestigation.fraudcase.application.RecommendationValidator;
import com.example.payment.demoFraudInvestigation.fraudcase.config.CapstoneProperties;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.EvidenceToolkit;
import java.util.*;

/** Deterministic, model-free processor. Every result lists the rule IDs fired and the input facts used. */
public class RulesFraudCaseAgent implements FraudCaseProcessor {
    private static final Set<ClaimedIssue> MERCHANT_ISSUES = Set.of(ClaimedIssue.NON_DELIVERY, ClaimedIssue.CANCELLED_SERVICE, ClaimedIssue.AMOUNT_DISPUTE);
    private static final Map<Classification, List<String>> PREFERRED_DOCS = Map.of(
            Classification.UNAUTHORISED_TRANSACTION, List.of("BFS-CARD-DISPUTE-001", "BFS-FRAUD-ESCALATION-004"),
            Classification.MERCHANT_OR_BILLING_DISPUTE, List.of("BFS-MERCHANT-DISPUTE-002"),
            Classification.DUPLICATE_OR_PROCESSING_ERROR, List.of("BFS-DUPLICATE-003"),
            Classification.CUSTOMER_QUERY, List.of("BFS-SLA-006"),
            Classification.INSUFFICIENT_EVIDENCE, List.of("BFS-FRAUD-ESCALATION-004"));

    record Outcome(String ruleId, Classification classification, RiskLevel risk, double confidence, String reason) {}

    record Facts(FraudCaseContext ctx, ToolRun run, int highSources, boolean policyFound, int minHighSources) {
        ClaimInput claim() { return ctx.claim(); }
    }

    private final EvidenceToolkit toolkit;
    private final CapstoneProperties props;
    private final Map<String, java.util.function.Function<Facts, Optional<Outcome>>> rules = new LinkedHashMap<>();

    public RulesFraudCaseAgent(EvidenceToolkit toolkit, CapstoneProperties props) {
        this.toolkit = toolkit;
        this.props = props;
        rules.put("R01-MISSING-EVIDENCE", f -> f.run().transactionLookupFailed() || !f.claim().consentToInvestigate()
                ? Optional.of(new Outcome("R01-MISSING-EVIDENCE", Classification.INSUFFICIENT_EVIDENCE, RiskLevel.MEDIUM, 0.3,
                        f.run().transactionLookupFailed() ? "Required transaction evidence is unavailable" : "Customer consent to investigate is not recorded"))
                : Optional.empty());
        rules.put("R02-NO-POLICY", f -> !f.policyFound()
                ? Optional.of(new Outcome("R02-NO-POLICY", Classification.INSUFFICIENT_EVIDENCE, RiskLevel.MEDIUM, 0.3,
                        "Policy evidence was not found above the configured similarity threshold; no procedure is invented"))
                : Optional.empty());
        rules.put("R07-CONTRADICTION", f -> !f.run().contradictions().isEmpty()
                ? Optional.of(new Outcome("R07-CONTRADICTION", Classification.INSUFFICIENT_EVIDENCE, RiskLevel.MEDIUM, 0.4,
                        "Contradictory signals: " + String.join("; ", f.run().contradictions())))
                : Optional.empty());
        rules.put("R03-DUPLICATE", f -> f.run().duplicateFingerprint()
                ? Optional.of(new Outcome("R03-DUPLICATE", Classification.DUPLICATE_OR_PROCESSING_ERROR, RiskLevel.MEDIUM, 0.8,
                        "A duplicate transaction fingerprint was found among the case transactions"))
                : Optional.empty());
        rules.put("R04-MERCHANT-DISPUTE", f -> f.claim().recognisesMerchant() && MERCHANT_ISSUES.contains(f.claim().claimedIssue())
                ? Optional.of(new Outcome("R04-MERCHANT-DISPUTE", Classification.MERCHANT_OR_BILLING_DISPUTE, RiskLevel.MEDIUM, 0.75,
                        "Customer recognises the merchant but disputes " + f.claim().claimedIssue()))
                : Optional.empty());
        rules.put("R06-CUSTOMER-QUERY", f -> f.claim().claimedIssue() == ClaimedIssue.QUERY
                ? Optional.of(new Outcome("R06-CUSTOMER-QUERY", Classification.CUSTOMER_QUERY, RiskLevel.LOW, 0.8,
                        "Customer reports no loss and asks for an explanation"))
                : Optional.empty());
        rules.put("R05-FRAUD-SIGNALS", f -> f.highSources() >= f.minHighSources()
                ? Optional.of(new Outcome("R05-FRAUD-SIGNALS", Classification.UNAUTHORISED_TRANSACTION, RiskLevel.HIGH,
                        f.highSources() > f.minHighSources() ? 0.86 : 0.8,
                        f.highSources() + " independently sourced high-severity signals"))
                : Optional.empty());
    }

    @Override
    public ProcessorMode mode() {
        return ProcessorMode.RULES;
    }

    @Override
    public FraudCaseRecommendation analyze(FraudCaseContext ctx) {
        ToolRun run = ctx.toolRun();
        Set<String> tools = InvestigationPlanner.toolsFor(ctx.claim());
        ctx.transactions().forEach(t -> toolkit.getTransactionDetails(run, t.transactionId()));
        if (tools.contains(EvidenceToolkit.GET_CUSTOMER)) toolkit.getCustomerRiskSignals(run);
        if (tools.contains(EvidenceToolkit.CHECK_DEVICE_GEO)) toolkit.checkDeviceAndGeoSignals(run);
        if (tools.contains(EvidenceToolkit.GET_MERCHANT)) {
            ctx.transactions().stream().map(TransactionInput::merchant).distinct().forEach(m -> toolkit.getMerchantRiskSignals(run, m));
        }
        if (tools.contains(EvidenceToolkit.GET_PRIOR)) toolkit.getPriorDisputes(run);

        ClaimInput claim = ctx.claim();
        Set<String> highSources = new LinkedHashSet<>();
        run.evidence().stream().filter(e -> e.severity() == Severity.HIGH).forEach(e -> highSources.add(e.source().split("@")[0]));
        if (!claim.recognisesMerchant() && claim.claimedIssue() == ClaimedIssue.UNAUTHORISED) highSources.add("customer-statement");
        Facts facts = new Facts(ctx, run, highSources.size(), ctx.policy().found(), props.rules().minHighSeveritySources());

        List<Outcome> fired = new ArrayList<>();
        for (String id : props.rules().priority()) {
            var rule = rules.get(id);
            if (rule != null) rule.apply(facts).ifPresent(fired::add);
        }
        Outcome winner = fired.isEmpty()
                ? new Outcome("R99-NO-MATCH", Classification.INSUFFICIENT_EVIDENCE, RiskLevel.MEDIUM, 0.3, "No rule matched the available evidence")
                : fired.get(0);
        if (fired.isEmpty()) fired.add(winner);

        Classification cls = winner.classification();
        Route route = Route.forClassification(cls);
        if (cls != Classification.INSUFFICIENT_EVIDENCE) toolkit.retrievePolicyEvidence(run, InvestigationPlanner.classificationQuery(cls));
        toolkit.calculateCaseSla(run, route.name(), winner.risk().name());

        List<PolicyCitation> citations = PREFERRED_DOCS.get(cls).stream().flatMap(doc -> run.retrievedChunks().stream()
                        .filter(c -> doc.equals(c.documentId())).max(Comparator.comparingDouble(PolicyChunk::score)).stream())
                .map(c -> new PolicyCitation(c.source(), c.section(), c.chunkId(), c.score())).toList();
        if (cls != Classification.INSUFFICIENT_EVIDENCE && citations.isEmpty()) {
            return insufficient(ctx, fired, facts, "Policy evidence for the proposed route was not found above the configured similarity threshold");
        }

        List<String> evidence = new ArrayList<>(claimFacts(claim));
        run.evidence().stream().filter(e -> e.severity() != Severity.LOW).forEach(e -> evidence.add(e.type() + ": " + e.value() + " [" + e.severity() + "]"));
        double confidence = run.contradictions().isEmpty() ? winner.confidence() : Math.min(winner.confidence(), 0.4);
        String rationale = "Rules " + fired.stream().map(Outcome::ruleId).toList() + ": " + winner.reason() + ". "
                + (run.slaQueue() == null ? "" : "Advisory SLA queue " + run.slaQueue() + ", target " + run.slaTarget() + ". ")
                + "Route for human review; no automated financial or customer action taken.";
        FraudCaseRecommendation rec = new FraudCaseRecommendation(ctx.caseId(), ProcessorMode.RULES, cls, winner.risk(), route, confidence, true,
                evidence, citations, List.copyOf(run.missingInformation()), List.copyOf(run.contradictions()),
                fired.stream().map(Outcome::ruleId).toList(), inputFacts(facts), List.copyOf(run.traceIds()), rationale, null);
        RecommendationValidator.requireValid(rec, ctx);
        return rec;
    }

    private FraudCaseRecommendation insufficient(FraudCaseContext ctx, List<Outcome> fired, Facts facts, String reason) {
        ToolRun run = ctx.toolRun();
        List<String> ids = new ArrayList<>(fired.stream().map(Outcome::ruleId).toList());
        ids.add(0, "R02-NO-POLICY");
        List<String> evidence = new ArrayList<>(claimFacts(ctx.claim()));
        run.evidence().stream().filter(e -> e.severity() != Severity.LOW).forEach(e -> evidence.add(e.type() + ": " + e.value() + " [" + e.severity() + "]"));
        List<String> missing = new ArrayList<>(run.missingInformation());
        missing.add("applicable policy evidence");
        return new FraudCaseRecommendation(ctx.caseId(), ProcessorMode.RULES, Classification.INSUFFICIENT_EVIDENCE, RiskLevel.MEDIUM,
                Route.MANUAL_REVIEW, 0.3, true, evidence, List.of(), missing, List.copyOf(run.contradictions()),
                ids.stream().distinct().toList(), inputFacts(facts), List.copyOf(run.traceIds()),
                reason + ". Manual review required; no automated action taken.", null);
    }

    private static List<String> claimFacts(ClaimInput c) {
        List<String> f = new ArrayList<>();
        f.add(c.recognisesMerchant() ? "customer recognises merchant" : "customer denies recognising merchant");
        f.add("claimed issue " + c.claimedIssue() + (c.cardPossession() ? ", card still in customer possession" : ", card not in customer possession"));
        return f;
    }

    private static List<String> inputFacts(Facts f) {
        ClaimInput c = f.claim();
        return List.of("claimedIssue=" + c.claimedIssue(), "recognisesMerchant=" + c.recognisesMerchant(),
                "cardPossession=" + c.cardPossession(), "consentToInvestigate=" + c.consentToInvestigate(),
                "duplicateFingerprint=" + f.run().duplicateFingerprint(), "highSeveritySources=" + f.highSources(),
                "minHighSeveritySources=" + f.minHighSources(), "policyFound=" + f.policyFound(),
                "contradictions=" + f.run().contradictions().size(), "transactionLookupFailed=" + f.run().transactionLookupFailed());
    }
}
