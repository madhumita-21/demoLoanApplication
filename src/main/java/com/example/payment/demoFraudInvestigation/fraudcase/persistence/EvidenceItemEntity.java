package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "evidence_item")
public class EvidenceItemEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long evidenceId;
    public String caseId;
    public Long recommendationId;
    public String type;
    @Column(name = "evidence_value", length = 1000) public String value;
    @Enumerated(EnumType.STRING) public Severity severity;
    public String source;
    public Instant observedAt;
}
