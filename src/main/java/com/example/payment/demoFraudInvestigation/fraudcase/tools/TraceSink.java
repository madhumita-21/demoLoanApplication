package com.example.payment.demoFraudInvestigation.fraudcase.tools;

public interface TraceSink {
    /** Persists a tool trace and returns its id such as tool-118. */
    String record(String caseId, String toolName, String requestHash, String status, long durationMs, String resultSummary);
}
