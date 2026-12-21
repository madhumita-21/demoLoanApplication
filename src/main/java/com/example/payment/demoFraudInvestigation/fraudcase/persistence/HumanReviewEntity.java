package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "human_review")
public class HumanReviewEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long reviewId;
    public String caseId;
    public Long recommendationId;
    @Enumerated(EnumType.STRING) public Disposition disposition;
    @Enumerated(EnumType.STRING) public Route finalRoute;
    @Column(length = 1000) public String reason;
    public String reviewer;
    public Instant reviewedAt;
}
