package com.tuncode.springai.infrastructure.entity;

import jakarta.persistence.*;
import lombok.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity(name = "lawsuit")
@Table(name = "LAWSUIT")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LawsuitEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "FILE_NO",
            length = 32, unique = true)
    private String fileNo;

    @Column(name = "TOPIC",
            nullable = false,
            length = 1020)
    private String topic;

    @Column(name = "DESCRIPTION",
            length = 4080)
    private String description;

    @Column(name = "ORGANIZATION_ID",
            nullable = false)
    private UUID organizationId;

    @Column(name = "ZONE_ID",
            nullable = false)
    private UUID zoneId;

    @Column(name = "REGION_ID",
            nullable = false)
    private UUID regionId;

    @Column(name = "VENUE_ID")
    private UUID venueId;

    @Column(name = "AMOUNT")
    private BigDecimal amount;

    @Column(name = "FINALIZED_AMOUNT")
    private BigDecimal finalizedAmount;

    @Column(name = "PAID_AMOUNT")
    private BigDecimal paidAmount;

    @Column(name = "SECRECY_NOTE")
    private String secrecyNote;

    @Column(name = "SECRECY_CHANGED_AT")
    private Instant secrecyChangedAt;

}
