package com.example.payment.demoFraudInvestigation.fraudcase.domain;

import java.time.Instant;

public record EvidenceSignal(String type, String value, Severity severity, String source, Instant observedAt) {
}
