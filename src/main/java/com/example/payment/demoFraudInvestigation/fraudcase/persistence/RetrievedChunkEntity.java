package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "retrieved_chunk")
public class RetrievedChunkEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public String caseId;
    public Long recommendationId;
    public String chunkId;
    public String source;
    public String documentId;
    public String version;
    public String section;
    public double score;
    @Column(length = 3000) public String text;
}
