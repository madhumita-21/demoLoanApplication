package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "transaction_claim", uniqueConstraints = @UniqueConstraint(columnNames = {"caseId", "transactionRef"}))
public class TransactionClaimEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long claimId;
    public String caseId;
    public String transactionRef;
    public Instant txnTimestamp;
    public BigDecimal amount;
    @Enumerated(EnumType.STRING) public Currency currency;
    public String merchant;
    @Enumerated(EnumType.STRING) public TransactionChannel channel;
    @Enumerated(EnumType.STRING) public TransactionStatus status;
    @Enumerated(EnumType.STRING) public ClaimedIssue issueType;
    @Column(length = 2000) public String statement;
}
