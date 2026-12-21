package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "recommendation")
public class RecommendationEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long recommendationId;
    public String caseId;
    @Enumerated(EnumType.STRING) public ProcessorMode mode;
    @Enumerated(EnumType.STRING) public Classification classification;
    @Enumerated(EnumType.STRING) public Route route;
    @Enumerated(EnumType.STRING) public RiskLevel risk;
    public double confidence;
    public boolean humanReviewRequired;
    @Column(length = 2000) public String rationale;
    @Column(length = 500) public String fallbackReason;
    @Column(length = 600) public String runConfig;
    public String schemaStatus;
    @Convert(converter = StringListConverter.class) @Column(length = 4000) public List<String> plan = new ArrayList<>();
    @Convert(converter = StringListConverter.class) @Column(length = 4000) public List<String> evidenceSummary = new ArrayList<>();
    @Convert(converter = StringListConverter.class) @Column(length = 2000) public List<String> missingInformation = new ArrayList<>();
    @Convert(converter = StringListConverter.class) @Column(length = 2000) public List<String> contradictions = new ArrayList<>();
    @Convert(converter = StringListConverter.class) @Column(length = 1000) public List<String> rulesFired = new ArrayList<>();
    @Convert(converter = StringListConverter.class) @Column(length = 4000) public List<String> inputFacts = new ArrayList<>();
    @Convert(converter = StringListConverter.class) @Column(length = 2000) public List<String> toolTraceIds = new ArrayList<>();
    public Instant createdAt;
}
