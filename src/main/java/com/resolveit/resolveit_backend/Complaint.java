package com.resolveit.resolveit_backend;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Entity
public class Complaint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    public Long id;

    @Column(unique = true)
    public String code; // RI-1024

    public String title;

    @Column(length = 2000)
    public String description;

    public String category;
    public String priority = "Medium"; // High, Medium or Low
    public String location;
    public Double latitude;
    public Double longitude;

    public boolean anonymous;

    @Column(unique = true)
    public String token; // secret code for anonymous complaints, like TK-7K2M9Q

    public boolean hasPhoto;

    public String department;
    public String officer = "Unassigned";
    public String ownerEmail;

    @ElementCollection(fetch = FetchType.EAGER)
    public Set<String> supporters = new HashSet<>();

    public int stage = 0; // 0 Received, 1 Assigned, 2 In Progress, 3 Fixed, 4 Verified
    public int reports = 1;
    public int reopened = 0;
    public int escalationLevel = 0;

    public Instant dueAt;
    public Instant createdAt = Instant.now();

    @OneToMany(mappedBy = "complaint", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @OrderBy("time ASC")
    public List<ComplaintUpdate> history = new ArrayList<>();
}