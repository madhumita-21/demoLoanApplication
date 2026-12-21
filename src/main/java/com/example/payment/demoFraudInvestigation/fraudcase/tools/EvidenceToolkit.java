package com.example.payment.demoFraudInvestigation.fraudcase.tools;

import com.example.payment.demoFraudInvestigation.fraudcase.config.CapstoneProperties;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import com.example.payment.demoFraudInvestigation.fraudcase.knowledge.PolicyKnowledgeService;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.*;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Function;

/**
 * Framework-neutral approved tool catalogue. Every call is allow-listed, argument-validated, time-boxed,
 * traced (hash of the request, never the payload) and records provenance. Failures never throw to the caller.
 */
public class EvidenceToolkit {
    public static final String GET_TRANSACTION = "getTransactionDetails";
    public static final String GET_CUSTOMER = "getCustomerRiskSignals";
    public static final String CHECK_DEVICE_GEO = "checkDeviceAndGeoSignals";
    public static final String GET_MERCHANT = "getMerchantRiskSignals";
    public static final String GET_PRIOR = "getPriorDisputes";
    public static final String CALC_SLA = "calculateCaseSla";
    public static final String RETRIEVE_POLICY = "retrievePolicyEvidence";
    public static final String SAVE_AUDIT = "saveAuditEvent";
    public static final Set<String> ALLOWED_TOOLS = Set.of(GET_TRANSACTION, GET_CUSTOMER, CHECK_DEVICE_GEO, GET_MERCHANT,
            GET_PRIOR, CALC_SLA, RETRIEVE_POLICY, SAVE_AUDIT);
    private static final Set<String> AGENT_EVENT_TYPES = Set.of("AGENT_NOTE", "EVIDENCE_REQUEST");
    private static final Executor POOL = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(r, "evidence-tool");
        t.setDaemon(true);
        return t;
    });

    private final EvidenceSource source;
    private final PolicyKnowledgeService policy;
    private final TraceSink traces;
    private final AuditLog audit;
    private final CapstoneProperties props;
    private final Clock clock;

    public EvidenceToolkit(EvidenceSource source, PolicyKnowledgeService policy, TraceSink traces, AuditLog audit,
                           CapstoneProperties props, Clock clock) {
        this.source = source;
        this.policy = policy;
        this.traces = traces;
        this.audit = audit;
        this.props = props;
        this.clock = clock;
    }

    public ToolResult<TransactionDetails> getTransactionDetails(ToolRun run, String transactionId) {
        ToolResult<TransactionDetails> r = exec(run, GET_TRANSACTION, "txn:" + transactionId, () -> {
            TransactionInput txn = run.transactions().stream().filter(t -> t.transactionId().equals(transactionId)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("transactionId is not part of this case"));
            return source.transaction(txn, run.transactions());
        }, d -> d.found() ? "found " + d.state() + " " + d.channel() + " auth=" + d.authenticationOutcome()
                + (d.duplicateFingerprint() ? " duplicateFingerprint" : "") : "transaction not found");
        String src = GET_TRANSACTION + "@" + source.name();
        if (!r.ok() || !r.data().found()) {
            run.transactionLookupFailed(true);
            run.addMissing("transaction record for " + transactionId);
            return r;
        }
        TransactionDetails d = r.data();
        add(run, "TRANSACTION_STATE", d.transactionId() + " " + d.state() + " " + d.channel() + " " + d.amount() + " " + d.currency()
                + " merchant " + d.maskedMerchant(), Severity.LOW, src);
        switch (d.authenticationOutcome()) {
            case "CHALLENGE_FAILED" -> add(run, "AUTHENTICATION", d.transactionId() + " authentication challenge failed", Severity.HIGH, src);
            case "NOT_PERFORMED" -> add(run, "AUTHENTICATION", d.transactionId() + " no authentication challenge performed", Severity.MEDIUM, src);
            case "CHALLENGE_PASSED" -> add(run, "AUTHENTICATION", d.transactionId() + " authentication challenge passed", Severity.LOW, src);
            default -> run.addMissing("authentication challenge outcome");
        }
        if (d.duplicateFingerprint()) {
            run.duplicateFingerprint(true);
            add(run, "DUPLICATE_FINGERPRINT", d.transactionId() + " shares merchant, amount and currency with another case transaction (fingerprint " + d.fingerprint() + ")", Severity.MEDIUM, src);
        }
        return r;
    }

    public ToolResult<CustomerRiskSignals> getCustomerRiskSignals(ToolRun run) {
        ToolResult<CustomerRiskSignals> r = exec(run, GET_CUSTOMER, "cust:" + run.customerRef(),
                () -> source.customer(run.customerRef(), run.accountAgeBand()), d -> d.signals().size() + " signals");
        String src = GET_CUSTOMER + "@" + source.name();
        if (!r.ok()) { run.addMissing("customer behavioural signals"); return r; }
        if (r.data().signals().isEmpty()) add(run, "CUSTOMER_BASELINE", "no behavioural anomalies configured; account age " + r.data().accountAgeBand(), Severity.LOW, src);
        r.data().signals().forEach(s -> add(run, "CUSTOMER_" + s.code(), s.description(), s.severity(), src));
        return r;
    }

    public ToolResult<DeviceGeoSignals> checkDeviceAndGeoSignals(ToolRun run) {
        ToolResult<DeviceGeoSignals> r = exec(run, CHECK_DEVICE_GEO, "dev:" + run.customerRef(), () -> source.deviceGeo(run.customerRef()),
                d -> "newDevice=" + d.newDevice() + " geo=" + d.geoAnomaly() + " confidence=" + d.confidence());
        String src = CHECK_DEVICE_GEO + "@" + source.name();
        if (!r.ok()) { run.addMissing("device and geo comparison"); return r; }
        DeviceGeoSignals d = r.data();
        if (d.newDevice()) add(run, "NEW_DEVICE", "transaction device not seen in recent known pattern (confidence " + d.confidence() + ")", Severity.HIGH, src);
        else add(run, "KNOWN_DEVICE", "device matches recent known pattern", Severity.LOW, src);
        if (!d.geoAnomaly().equals("NONE")) {
            add(run, "GEO_ANOMALY", d.geoAnomaly() + " geo anomaly: ~" + d.distanceKm() + " km within " + d.hoursSinceLastKnownActivity() + " h of last known activity",
                    d.geoAnomaly().equals("STRONG") ? Severity.HIGH : Severity.MEDIUM, src);
        }
        d.contradictions().forEach(c -> { run.addContradiction(c); add(run, "CONTRADICTION", c, Severity.MEDIUM, src); });
        return r;
    }

    public ToolResult<MerchantRiskSignals> getMerchantRiskSignals(ToolRun run, String merchantRef) {
        ToolResult<MerchantRiskSignals> r = exec(run, GET_MERCHANT, "mrc:" + merchantRef, () -> {
            if (run.transactions().stream().noneMatch(t -> t.merchant().equals(merchantRef))) {
                throw new IllegalArgumentException("merchant is not part of this case");
            }
            return source.merchant(merchantRef);
        }, d -> d.category() + " disputeRate=" + d.priorDisputeRateBand() + " flags=" + d.riskFlags());
        if (!r.ok()) { run.addMissing("merchant risk profile"); return r; }
        MerchantRiskSignals d = r.data();
        add(run, "MERCHANT_PROFILE", merchantRef + " category " + d.category() + ", prior dispute-rate band " + d.priorDisputeRateBand()
                + (d.riskFlags().isEmpty() ? "" : ", flags " + d.riskFlags()), d.severity(), GET_MERCHANT + "@" + source.name());
        return r;
    }

    public ToolResult<PriorDisputes> getPriorDisputes(ToolRun run) {
        ToolResult<PriorDisputes> r = exec(run, GET_PRIOR, "prior:" + run.customerRef(), () -> source.priorDisputes(run.customerRef()),
                d -> d.last30Days() + "/" + d.last90Days() + "/" + d.last365Days() + " disputes (30/90/365d)");
        if (!r.ok()) { run.addMissing("prior dispute history"); return r; }
        PriorDisputes d = r.data();
        add(run, "PRIOR_DISPUTES", d.last30Days() + " in 30d, " + d.last90Days() + " in 90d, " + d.last365Days() + " in 365d",
                d.last90Days() >= 2 ? Severity.MEDIUM : Severity.LOW, GET_PRIOR + "@" + source.name());
        return r;
    }

    public ToolResult<CaseSla> calculateCaseSla(ToolRun run, String route, String riskLevel) {
        ToolResult<CaseSla> r = exec(run, CALC_SLA, "sla:" + route + ":" + riskLevel, () -> {
            Route rt;
            RiskLevel risk;
            try {
                rt = Route.valueOf(String.valueOf(route));
                risk = RiskLevel.valueOf(String.valueOf(riskLevel));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("route or riskLevel is not an allowed value");
            }
            int base = props.sla().hours().getOrDefault(rt.name(), 48);
            int hours = risk == RiskLevel.HIGH ? (int) Math.max(1, Math.round(base * props.sla().highRiskMultiplier())) : base;
            Instant start = run.reportedAt() == null ? clock.instant() : run.reportedAt();
            return new CaseSla(rt.name(), start.plus(Duration.ofHours(hours)), hours,
                    "Base " + base + "h for " + rt + (risk == RiskLevel.HIGH ? ", shortened for HIGH risk" : "") + "; counted from the report time");
        }, d -> d.queue() + " target " + d.targetHours() + "h");
        if (r.ok()) run.sla(r.data().queue(), r.data().targetAt().toString());
        return r;
    }

    public ToolResult<PolicyEvidence> retrievePolicyEvidence(ToolRun run, String query) {
        ToolResult<PolicyEvidence> r = exec(run, RETRIEVE_POLICY, "policy:" + query, () -> {
            if (query == null || query.isBlank() || query.length() > 500) throw new IllegalArgumentException("query must be 1-500 characters");
            PolicyRetrieval pr = policy.search(query);
            String note = pr.found() ? pr.chunks().size() + " chunk(s) above threshold " + pr.threshold()
                    : "Policy evidence was not found above threshold " + pr.threshold() + "; do not invent a procedure";
            return new PolicyEvidence(query, pr.threshold(), pr.found(), note, pr.chunks());
        }, d -> d.found() ? d.chunks().stream().map(c -> c.chunkId() + "(" + c.score() + ")").toList().toString() : "no chunk above threshold");
        if (r.ok()) {
            for (PolicyChunk c : r.data().chunks()) {
                if (run.retrievedChunks().stream().noneMatch(x -> x.chunkId().equals(c.chunkId()))) run.retrievedChunks().add(c);
            }
        }
        return r;
    }

    public ToolResult<AuditReceipt> saveAuditEvent(ToolRun run, String eventType, String note) {
        return exec(run, SAVE_AUDIT, "audit:" + eventType + ":" + note, () -> {
            if (!AGENT_EVENT_TYPES.contains(eventType)) throw new IllegalArgumentException("eventType must be one of " + AGENT_EVENT_TYPES);
            String safe = note == null ? "" : note.substring(0, Math.min(note.length(), 300));
            return audit.append(run.caseId(), eventType, "AGENT", safe);
        }, d -> "event " + d.eventId());
    }

    private void add(ToolRun run, String type, String value, Severity severity, String src) {
        run.evidence().add(new EvidenceSignal(type, value, severity, src, clock.instant()));
    }

    private <T> ToolResult<T> exec(ToolRun run, String tool, String requestKey, Callable<T> call, Function<T, String> summarize) {
        if (!ALLOWED_TOOLS.contains(tool)) throw new IllegalStateException("Tool not allow-listed: " + tool);
        long start = System.nanoTime();
        T data = null;
        String status = "OK";
        String error = null;
        try {
            data = CompletableFuture.supplyAsync(() -> {
                try {
                    return call.call();
                } catch (RuntimeException e) {
                    throw e;
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }, POOL).get(props.tools().timeoutMs(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            status = "TIMEOUT";
            error = "Tool timed out; no result available";
        } catch (ExecutionException e) {
            Throwable c = e.getCause();
            if (c instanceof IllegalArgumentException) {
                status = "REJECTED";
                error = c.getMessage();
            } else {
                status = "FAILED";
                error = "Tool unavailable; no result available";
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            status = "FAILED";
            error = "Tool interrupted";
        }
        long ms = (System.nanoTime() - start) / 1_000_000;
        String summary = data != null ? summarize.apply(data) : error;
        String traceId = traces.record(run.caseId(), tool, DeterministicEvidenceSource.sha256(requestKey).substring(0, 16), status, ms, summary);
        run.traceIds().add(traceId);
        run.toolsCalled().add(tool);
        if (!status.equals("OK")) run.failedTools().add(tool);
        return new ToolResult<>(status.equals("OK"), data, error, traceId, source.name());
    }
}
