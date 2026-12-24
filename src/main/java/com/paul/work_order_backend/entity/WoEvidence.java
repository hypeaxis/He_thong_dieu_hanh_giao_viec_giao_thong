package com.paul.work_order_backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.SequenceGenerator;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "wo_evidences")
@Getter
@Setter
@NoArgsConstructor
public class WoEvidence {

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "seq_wo_evidences_gen")
    @SequenceGenerator(name = "seq_wo_evidences_gen", sequenceName = "seq_wo_evidences", allocationSize = 1)
    @Column(name = "id", nullable = false)
    private Long id;

    @Column(name = "ticket_id", nullable = false)
    private Long ticketId;

    @Column(name = "assignment_no", nullable = false)
    private long assignmentNo;

    @Column(name = "submitted_by", nullable = false)
    private Long submittedBy;

    @Lob
    @Column(name = "description")
    private String description;

    @Lob
    @Column(name = "image_keys", nullable = false)
    private String imageKeys = "[]";

    @Column(name = "submitted_at", nullable = false)
    private OffsetDateTime submittedAt;
}
