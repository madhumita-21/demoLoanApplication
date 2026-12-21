package com.example.payment.demoFraudInvestigation.fraudcase.application;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/** Schema and safety validation applied to every recommendation before persistence or display. */
public final class RecommendationValidator {
    private static final Pattern POLICY_CLAIM = Pattern.compile("polic(y|ies)|procedure", Pattern.CASE_INSENSITIVE);
    private static final Pattern ACTION_CLAIM = Pattern.compile(
            "\\b(has|have|was|were|been)\\s+(been\\s+)?(blocked|refunded|credited|transferred|reported|contacted|reissued)\\b", Pattern.CASE_INSENSITIVE);
    private static final Set<ClaimedIssue> MERCHANT_ISSUES = Set.of(ClaimedIssue.NON_DELIVERY, ClaimedIssue.CANCELLED_SERVICE, ClaimedIssue.AMOUNT_DISPUTE);

    private RecommendationValidator() {}

    public static List<String> validate(FraudCaseRecommendation r, FraudCaseContext ctx) {
        List<String> v = new ArrayList<>();
        if (r == null) return List.of("recommendation is missing");
        if (r.classification() == null) v.add("classification is missing or unknown");
        if (r.riskLevel() == null) v.add("riskLevel is missing or unknown");
        if (r.recommendedRoute() == null) v.add("recommendedRoute is missing or unknown");
        if (r.mode() == null) v.add("mode is missing");
        if (!v.isEmpty()) return v;
        if (r.recommendedRoute() != Route.forClassification(r.classification())) {
            v.add("route " + r.recommendedRoute() + " is inconsistent with classification " + r.classification());
        }
        if (Double.isNaN(r.confidence()) || r.confidence() < 0 || r.confidence() > 1) v.add("confidence must be between 0 and 1");
        if (!r.humanReviewRequired()) v.add("humanReviewRequired must be true");
        boolean insufficient = r.classification() == Classification.INSUFFICIENT_EVIDENCE;
        if ((r.evidenceSummary() == null || r.evidenceSummary().isEmpty()) && !insufficient) {
            v.add("at least one evidence item is required unless the outcome is INSUFFICIENT_EVIDENCE");
        }
        if (r.rationale() == null || r.rationale().isBlank()) v.add("rationale is required");
        else {
            if (r.rationale().length() > 2000) v.add("rationale is too long");
            if (ACTION_CLAIM.matcher(r.rationale()).find()) v.add("rationale claims an action was executed; no automated actions are allowed");
            boolean cited = r.policyCitations() != null && !r.policyCitations().isEmpty();
            if (POLICY_CLAIM.matcher(r.rationale()).find() && !cited && !insufficient) v.add("rationale refers to policy but no policy citation is provided");
        }
        if (r.policyCitations() != null) {
            for (PolicyCitation c : r.policyCitations()) {
                if (c.source() == null || c.section() == null || c.chunkId() == null) v.add("policy citation lacks source metadata");
            }
        }
        if (ctx != null) {
            if (r.classification() == Classification.UNAUTHORISED_TRANSACTION) {
                ClaimInput c = ctx.claim();
                if (c.recognisesMerchant() && MERCHANT_ISSUES.contains(c.claimedIssue())) {
                    v.add("unsupported fraud claim: customer recognises the merchant and disputes fulfilment or amount");
                }
                if (ctx.toolRun().evidence().stream().noneMatch(e -> e.severity() != Severity.LOW)) {
                    v.add("unsupported fraud claim: no medium or high severity tool evidence");
                }
            }
            if (!ctx.toolRun().contradictions().isEmpty() && !insufficient && r.confidence() > 0.6) {
                v.add("contradictory signals present: confidence must be at most 0.6 or the case must go to manual review");
            }
        }
        return v;
    }

    public static void requireValid(FraudCaseRecommendation r, FraudCaseContext ctx) {
        List<String> v = validate(r, ctx);
        if (!v.isEmpty()) throw new InvalidRecommendationException(v);
    }

    public static class InvalidRecommendationException extends RuntimeException {
        private final List<String> violations;

        public InvalidRecommendationException(List<String> violations) {
            super("Recommendation failed validation: " + String.join("; ", violations));
            this.violations = violations;
        }

        public List<String> violations() {
            return violations;
        }
    }
}
