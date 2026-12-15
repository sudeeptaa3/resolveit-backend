package com.resolveit.resolveit_backend;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@EnableScheduling
public class SlaScheduler {

    private static final String[] LEVELS = {"Department Officer", "Department Head", "Municipal Commissioner"};

    private final ComplaintRespository complaints;

    public SlaScheduler(ComplaintRespository complaints) {
        this.complaints = complaints;
    }

    // Runs 10 seconds after startup, then every minute
    @Scheduled(initialDelay = 10000, fixedRate = 60000)
    @Transactional
    public void escalateOverdue() {
        // Stage below 3 means not yet fixed, and the deadline has passed
        List<Complaint> overdue = complaints.findByStageLessThanAndDueAtBefore(3, Instant.now());

        for (Complaint c : overdue) {
            int top = LEVELS.length - 1;
            String note;

            if (c.escalationLevel < top) {
                c.escalationLevel += 1;
                note = "SLA missed. Escalated to " + LEVELS[c.escalationLevel] + ". New deadline: 12 hours";
            } else {
                note = "SLA missed again. Still with " + LEVELS[top] + ". New deadline: 12 hours";
            }

            c.priority = "High";
            c.dueAt = Instant.now().plus(Duration.ofHours(12));
            c.history.add(new ComplaintUpdate(c, c.stage, note, Instant.now()));
            complaints.save(c);
        }

        if (!overdue.isEmpty()) {
            System.out.println("SLA job escalated " + overdue.size() + " complaint(s)");
        }
    }
}