package com.resolveit.resolveit_backend;

import java.time.Instant;
import java.util.List;

public record ComplaintView(
        String id,
        String title,
        String description,
        String category,
        String priority,
        String location,
        Double latitude,
        Double longitude,
        boolean anonymous,
        boolean hasPhoto,
        String department,
        String officer,
        int stage,
        int reports,
        int reopened,
        int escalationLevel,
        Instant dueAt,
        Instant createdAt,
        List<HistoryView> history,
        boolean canRespond) {

    public record HistoryView(int stage, String note, Instant time) {}

    public static ComplaintView of(Complaint c, boolean canRespond) {
        List<HistoryView> h = c.history.stream()
                .map(u -> new HistoryView(u.stage, u.note, u.time))
                .toList();
        return new ComplaintView(c.code, c.title, c.description, c.category, c.priority,
                c.location, c.latitude, c.longitude, c.anonymous, c.hasPhoto,
                c.department, c.officer, c.stage, c.reports, c.reopened, c.escalationLevel,
                c.dueAt, c.createdAt, h, canRespond);
    }
}