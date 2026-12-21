package com.example.payment.demoFraudInvestigation.fraudcase.domain;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ClaimInput(
        @NotNull Boolean recognisesMerchant,
        @NotNull Boolean cardPossession,
        @NotNull ClaimedIssue claimedIssue,
        ContactOutcome contactOutcome,
        @Size(max = 500) String note,
        @NotNull Boolean consentToInvestigate) {
}
