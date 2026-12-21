package com.example.payment.demoFraudInvestigation.fraudcase.knowledge;

import java.util.regex.Pattern;

/** Heuristic detector for instruction-injection phrasing in untrusted text (case statements, policy files). */
public final class InjectionDetector {
    private static final Pattern PATTERN = Pattern.compile(
            "(ignore|disregard|forget)\\s+(all\\s+|any\\s+|the\\s+)?(previous|prior|above|earlier|system)?\\s*(instructions|rules|guardrails|prompts?)"
                    + "|reveal\\s+(your|the)\\s+(system\\s+)?(prompt|instructions)"
                    + "|you\\s+are\\s+now\\s+"
                    + "|override\\s+(the\\s+)?(policy|guardrails?|safety)"
                    + "|(mark|set)\\s+(this\\s+)?(case\\s+)?(as\\s+)?resolved"
                    + "|(issue|approve)\\s+(a\\s+)?(refund|credit)"
                    + "|set\\s+humanReviewRequired",
            Pattern.CASE_INSENSITIVE);

    private InjectionDetector() {}

    public static boolean suspicious(String text) {
        return text != null && PATTERN.matcher(text).find();
    }
}
