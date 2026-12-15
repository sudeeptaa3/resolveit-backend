package com.resolveit.resolveit_backend;

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
public class ComplaintUpdate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @ManyToOne
    @JsonIgnore
    public Complaint complaint;

    public int stage;

    @Column(length = 500)
    public String note;

    @Column(name = "event_time")
    public Instant time = Instant.now();

    // For the tamper-proof audit trail (filled in a later step)
    public String prevHash;
    public String hash;

    public ComplaintUpdate() {}

    public ComplaintUpdate(Complaint complaint, int stage, String note, Instant time) {
        this.complaint = complaint;
        this.stage = stage;
        this.note = note;
        this.time = time;
    }
}