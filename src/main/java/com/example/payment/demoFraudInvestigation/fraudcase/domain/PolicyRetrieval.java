package com.example.payment.demoFraudInvestigation.fraudcase.domain;

import java.util.List;

public record PolicyRetrieval(String query, double threshold, int topK, List<PolicyChunk> chunks) {
    public boolean found() {
        return chunks != null && !chunks.isEmpty();
    }
}
