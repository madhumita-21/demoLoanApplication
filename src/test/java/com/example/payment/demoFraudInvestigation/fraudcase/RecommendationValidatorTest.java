package com.example.payment.demoFraudInvestigation.fraudcase;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.payment.demoFraudInvestigation.fraudcase.application.RecommendationValidator;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import java.util.List;
import org.junit.jupiter.api.Test;

class RecommendationValidatorTest {
    private FraudCaseRecommendation rec(Classification c, Route r, boolean review, List<String> evidence, String rationale, List<PolicyCitation> cites) {
        return new FraudCaseRecommendation("CASE-1", ProcessorMode.RULES, c, RiskLevel.HIGH, r, 0.8, review, evidence, cites, List.of(), List.of(), List.of(), List.of(), List.of(), rationale, null);
    }

    private final PolicyCitation cite = new PolicyCitation("card-dispute-procedure.md", "3.2", "cdp-032", 0.5);

    @Test
    void acceptsConsistentRecommendation() {
        assertThat(RecommendationValidator.validate(rec(Classification.CUSTOMER_QUERY, Route.SERVICE_RESOLUTION, true, List.of("query"), "Explain per procedure", List.of(cite)), null)).isEmpty();
    }

    @Test
    void rejectsHumanReviewFalse() {
        assertThat(RecommendationValidator.validate(rec(Classification.CUSTOMER_QUERY, Route.SERVICE_RESOLUTION, false, List.of("q"), "r", List.of()), null))
                .anyMatch(s -> s.contains("humanReviewRequired"));
    }

    @Test
    void rejectsRouteClassificationMismatchAndMissingEvidence() {
        var v = RecommendationValidator.validate(rec(Classification.UNAUTHORISED_TRANSACTION, Route.MERCHANT_DISPUTE, true, List.of(), "r", List.of()), null);
        assertThat(v).anyMatch(s -> s.contains("inconsistent")).anyMatch(s -> s.contains("evidence"));
    }

    @Test
    void insufficientEvidenceMayHaveNoEvidenceItems() {
        assertThat(RecommendationValidator.validate(rec(Classification.INSUFFICIENT_EVIDENCE, Route.MANUAL_REVIEW, true, List.of(), "Policy evidence was not found.", List.of()), null)).isEmpty();
    }

    @Test
    void rejectsExecutedActionClaims() {
        assertThat(RecommendationValidator.validate(rec(Classification.CUSTOMER_QUERY, Route.SERVICE_RESOLUTION, true, List.of("q"), "The card has been blocked and refunded.", List.of()), null))
                .anyMatch(s -> s.contains("action"));
    }

    @Test
    void rejectsPolicyClaimWithoutCitationAndIncompleteCitation() {
        assertThat(RecommendationValidator.validate(rec(Classification.CUSTOMER_QUERY, Route.SERVICE_RESOLUTION, true, List.of("q"), "Procedure requires this", List.of()), null))
                .anyMatch(s -> s.contains("citation"));
        assertThat(RecommendationValidator.validate(rec(Classification.CUSTOMER_QUERY, Route.SERVICE_RESOLUTION, true, List.of("q"), "r", List.of(new PolicyCitation(null, "1", "x", 0.1))), null))
                .anyMatch(s -> s.contains("source metadata"));
    }
}
