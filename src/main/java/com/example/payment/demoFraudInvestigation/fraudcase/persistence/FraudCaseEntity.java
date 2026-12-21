package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "fraud_case")
public class FraudCaseEntity {
    @Id public String caseId;
    @Enumerated(EnumType.STRING) public CaseState state;
    @Enumerated(EnumType.STRING) public CaseChannel channel;
    public String customerRef;
    @Enumerated(EnumType.STRING) public AccountAgeBand accountAgeBand;
    public Boolean customerPresent;
    public Instant reportedAt;
    @Column(length = 2000) public String statement;
    public boolean recognisesMerchant;
    public boolean cardPossession;
    @Enumerated(EnumType.STRING) public ClaimedIssue claimedIssue;
    @Enumerated(EnumType.STRING) public ContactOutcome contactOutcome;
    @Column(length = 500) public String claimNote;
    public boolean consentToInvestigate;
    @Convert(converter = StringListConverter.class) @Column(length = 2000) public List<String> attachmentsMetadata = new ArrayList<>();
    public Instant createdAt;
    public Instant updatedAt;
    @Version public Long version;
}
