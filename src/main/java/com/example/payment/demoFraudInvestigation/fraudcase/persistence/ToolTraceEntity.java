package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "tool_trace")
public class ToolTraceEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long traceId;
    public String caseId;
    public String toolName;
    public String requestHash;
    public String status;
    public long durationMs;
    @Column(length = 600) public String resultSummary;
    public Instant createdAt;
}
