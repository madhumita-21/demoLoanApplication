package com.example.payment.demoFraudInvestigation.fraudcase.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Case facts visible to tools plus a collector of tool activity for one analysis run. */
public final class ToolRun {
    private final String caseId;
    private final String customerRef;
    private final AccountAgeBand accountAgeBand;
    private final Instant reportedAt;
    private final List<TransactionInput> transactions;
    private final List<String> traceIds = Collections.synchronizedList(new ArrayList<>());
    private final List<EvidenceSignal> evidence = Collections.synchronizedList(new ArrayList<>());
    private final Set<String> toolsCalled = Collections.synchronizedSet(new LinkedHashSet<>());
    private final Set<String> failedTools = Collections.synchronizedSet(new LinkedHashSet<>());
    private final List<String> contradictions = Collections.synchronizedList(new ArrayList<>());
    private final List<String> missingInformation = Collections.synchronizedList(new ArrayList<>());
    private final List<PolicyChunk> retrievedChunks = Collections.synchronizedList(new ArrayList<>());
    private volatile boolean duplicateFingerprint;
    private volatile boolean transactionLookupFailed;
    private volatile String slaQueue;
    private volatile String slaTarget;

    public ToolRun(String caseId, String customerRef, AccountAgeBand accountAgeBand, Instant reportedAt,
                   List<TransactionInput> transactions) {
        this.caseId = caseId;
        this.customerRef = customerRef;
        this.accountAgeBand = accountAgeBand;
        this.reportedAt = reportedAt;
        this.transactions = List.copyOf(transactions);
    }

    public String caseId() { return caseId; }
    public String customerRef() { return customerRef; }
    public AccountAgeBand accountAgeBand() { return accountAgeBand; }
    public Instant reportedAt() { return reportedAt; }
    public List<TransactionInput> transactions() { return transactions; }
    public List<String> traceIds() { return traceIds; }
    public List<EvidenceSignal> evidence() { return evidence; }
    public Set<String> toolsCalled() { return toolsCalled; }
    public Set<String> failedTools() { return failedTools; }
    public List<String> contradictions() { return contradictions; }
    public List<String> missingInformation() { return missingInformation; }
    public List<PolicyChunk> retrievedChunks() { return retrievedChunks; }
    public boolean duplicateFingerprint() { return duplicateFingerprint; }
    public void duplicateFingerprint(boolean v) { this.duplicateFingerprint = v; }
    public boolean transactionLookupFailed() { return transactionLookupFailed; }
    public void transactionLookupFailed(boolean v) { this.transactionLookupFailed = v; }
    public String slaQueue() { return slaQueue; }
    public String slaTarget() { return slaTarget; }
    public void sla(String queue, String target) { this.slaQueue = queue; this.slaTarget = target; }

    public void addMissing(String item) {
        if (!missingInformation.contains(item)) missingInformation.add(item);
    }

    public void addContradiction(String item) {
        if (!contradictions.contains(item)) contradictions.add(item);
    }
}
