package com.example.payment.demoFraudInvestigation.fraudcase.persistence;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.*;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Immutable;

@Entity
@Immutable
@Table(name = "audit_event")
public class AuditEventEntity {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) @Column(updatable = false) public Long eventId;
    @Column(updatable = false) public String caseId;
    @Column(updatable = false) public String eventType;
    @Column(updatable = false) public String actorType;
    @Column(updatable = false) public Instant timestamp;
    @Column(updatable = false) public String payloadHash;
    @Column(updatable = false, length = 400) public String detail;
}
