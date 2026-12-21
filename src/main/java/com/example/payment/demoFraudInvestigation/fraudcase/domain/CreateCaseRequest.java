package com.example.payment.demoFraudInvestigation.fraudcase.domain;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;

public record CreateCaseRequest(
        @NotNull CaseChannel channel,
        @NotBlank @Pattern(regexp = "^[A-Z]{3,5}-[A-Z0-9]{3,16}$", message = "must be a masked/tokenised reference such as CUST-9F2A") String customerRef,
        @NotNull AccountAgeBand accountAgeBand,
        Boolean customerPresent,
        Instant reportedAt,
        @NotBlank @Size(max = 2000) String statement,
        @NotEmpty @Size(max = 20) List<@Valid TransactionInput> transactions,
        @NotNull @Valid ClaimInput claim,
        @Size(max = 10) List<@Size(max = 100) String> attachmentsMetadata) {
}
