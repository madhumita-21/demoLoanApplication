package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Immutable;

@Entity
@Table(name = "policy_citation")
public class PolicyCitationEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) public Long id;
    public Long recommendationId;
    public String source;
    public String section;
    public String chunkId;
    public Double score;
}
