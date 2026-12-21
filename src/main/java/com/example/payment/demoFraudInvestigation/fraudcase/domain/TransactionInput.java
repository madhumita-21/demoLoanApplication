package com.example.payment.demoFraudInvestigation.fraudcase.domain;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.math.BigDecimal;
import java.time.Instant;

public record TransactionInput(
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9-]{3,40}$", message = "must be a masked reference (letters, digits, hyphen)") String transactionId,
        Instant timestamp,
        @NotNull @DecimalMin(value = "0.00", inclusive = false) BigDecimal amount,
        @NotNull Currency currency,
        @NotBlank @Pattern(regexp = "^[A-Za-z0-9-]{3,40}$", message = "must be a masked merchant reference") String merchant,
        @NotNull TransactionChannel channel,
        @NotNull TransactionStatus status) {
}
