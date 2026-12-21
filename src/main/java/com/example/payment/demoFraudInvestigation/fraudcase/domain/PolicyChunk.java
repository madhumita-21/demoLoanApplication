package com.example.payment.demoFraudInvestigation.fraudcase.domain;

public record PolicyChunk(String chunkId, String source, String documentId, String version, String section,
                          String title, double score, String text) {
}
