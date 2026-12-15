package com.resolveit.resolveit_backend;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class ComplaintController {

    public record NewComplaint(String title, String category, String description, String location,
                               Double latitude, Double longitude, Boolean anonymous, Boolean hasPhoto) {}
    public record Created(ComplaintView complaint, String token) {}
    public record StatusChange(Integer stage, String note, String department) {}
    public record Supported(int reports, String priority) {}

    private static final String[] STAGE_NAMES = {"Received", "Assigned", "In Progress", "Fixed", "Verified"};
    private static final String[] LEVELS = {"Department Officer", "Department Head", "Municipal Commissioner"};

    private static final Map<String, String> DEPARTMENT_FOR = Map.of(
            "Water Supply", "Water Department",
            "Electricity", "Electricity Department",
            "Roads & Potholes", "Roads Department",
            "Garbage & Sanitation", "Sanitation Department",
            "Streetlight", "Electricity Department",
            "Other", "General Department");
    private static final Set<String> VALID_DEPARTMENTS = Set.copyOf(DEPARTMENT_FOR.values());

    private static final Set<String> STOP_WORDS =
            Set.of("street", "road", "main", "near", "colony", "opposite", "behind", "not", "working");

    private final ComplaintRespository complaints;
    private final SecureRandom random = new SecureRandom();

    public ComplaintController(ComplaintRespository complaints) {
        this.complaints = complaints;
    }

    // ---------- helpers ----------

    private static ResponseEntity<Map<String, String>> fail(HttpStatus status, String code) {
        return ResponseEntity.status(status).body(Map.of("error", code));
    }

    private static String role(Jwt jwt) {
        return jwt == null ? null : jwt.getClaimAsString("role");
    }

    private static boolean isStaff(Jwt jwt) {
        String r = role(jwt);
        return "officer".equals(r) || "admin".equals(r);
    }

    // The complaint's owner, or someone holding the secret token of an anonymous complaint
    private static boolean canRespond(Complaint c, Jwt jwt, String token) {
        boolean owner = jwt != null && c.ownerEmail != null && c.ownerEmail.equals(jwt.getSubject());
        boolean holder = token != null && c.token != null && c.token.equals(token);
        return owner || holder;
    }

    private void addHistory(Complaint c, String note) {
        c.history.add(new ComplaintUpdate(c, c.stage, note, Instant.now()));
    }

    private String nextCode() {
        int highest = 1000;
        for (Complaint x : complaints.findAll()) {
            try {
                highest = Math.max(highest, Integer.parseInt(x.code.replace("RI-", "")));
            } catch (Exception ignored) {
                // codes that are not numeric are skipped
            }
        }
        return "RI-" + (highest + 1);
    }

    // No confusing characters like 0/O or 1/I
    private String uniqueToken() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        while (true) {
            StringBuilder sb = new StringBuilder("TK-");
            for (int i = 0; i < 6; i++) sb.append(chars.charAt(random.nextInt(chars.length())));
            if (complaints.findByToken(sb.toString()).isEmpty()) return sb.toString();
        }
    }

    private static Set<String> words(String text) {
        Set<String> out = new HashSet<>();
        if (text == null) return out;
        for (String w : text.toLowerCase().split("[^a-z0-9]+")) {
            if (w.length() >= 4 && !STOP_WORDS.contains(w)) out.add(w);
        }
        return out;
    }

    private static double km(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double x = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return 6371 * 2 * Math.atan2(Math.sqrt(x), Math.sqrt(1 - x));
    }

    // ---------- reading ----------

    @GetMapping("/complaints")
    public ResponseEntity<?> list(@AuthenticationPrincipal Jwt jwt) {
        String role = role(jwt);
        List<Complaint> found;
        if ("admin".equals(role)) {
            found = complaints.findAll();
        } else if ("officer".equals(role)) {
            found = complaints.findByDepartment(jwt.getClaimAsString("department"));
        } else {
            found = complaints.findByOwnerEmail(jwt.getSubject());
        }
        return ResponseEntity.ok(found.stream()
                .map(c -> ComplaintView.of(c, canRespond(c, jwt, null)))
                .toList());
    }

    @GetMapping("/track/{query}")
    public ResponseEntity<?> track(@PathVariable("query") String query, @AuthenticationPrincipal Jwt jwt) {
        String q = query.trim().toUpperCase();
        boolean byToken = q.startsWith("TK-");
        Optional<Complaint> found = byToken ? complaints.findByToken(q) : complaints.findByCode(q);
        if (found.isEmpty()) return fail(HttpStatus.NOT_FOUND, "not_found");

        Complaint c = found.get();
        // Anonymous complaints open by ID only for staff. Everyone else needs the secret token.
        if (c.anonymous && !byToken && !isStaff(jwt)) return fail(HttpStatus.FORBIDDEN, "private");

        return ResponseEntity.ok(ComplaintView.of(c, canRespond(c, jwt, byToken ? q : null)));
    }

    @GetMapping("/complaints/similar")
    public List<ComplaintView> similar(
            @RequestParam("category") String category,
            @RequestParam(value = "location", required = false) String location,
            @RequestParam(value = "title", required = false) String title,
            @RequestParam(value = "lat", required = false) Double lat,
            @RequestParam(value = "lng", required = false) Double lng) {

        // Anonymous complaints are never suggested, so their details cannot leak
        List<Complaint> sameCategory = complaints.findAll().stream()
                .filter(c -> c.stage < 4 && !c.anonymous && category.equals(c.category))
                .toList();

        Set<String> locWords = words(location);
        Set<String> titleWords = words(title);

        List<Complaint> strong = sameCategory.stream().filter(c -> {
            if (lat != null && lng != null && c.latitude != null && c.longitude != null
                    && km(lat, lng, c.latitude, c.longitude) <= 0.5) return true;
            if (!Collections.disjoint(words(c.location), locWords)) return true;
            return !Collections.disjoint(words(c.title), titleWords);
        }).toList();

        List<Complaint> pick = strong.isEmpty() ? sameCategory : strong;
        return pick.stream().limit(3).map(c -> ComplaintView.of(c, false)).toList();
    }

    // ---------- filing and "Me too" ----------

    @PostMapping("/complaints")
    @Transactional
    public ResponseEntity<?> create(@RequestBody NewComplaint req, @AuthenticationPrincipal Jwt jwt) {
        if (isBlank(req.title()) || isBlank(req.category()) || isBlank(req.description()) || isBlank(req.location())) {
            return fail(HttpStatus.BAD_REQUEST, "invalid_details");
        }

        boolean anon = Boolean.TRUE.equals(req.anonymous());

        Complaint c = new Complaint();
        c.code = nextCode();
        c.title = req.title().trim();
        c.description = req.description().trim();
        c.category = req.category();
        c.location = req.location().trim();
        c.latitude = req.latitude();
        c.longitude = req.longitude();
        c.anonymous = anon;
        c.hasPhoto = Boolean.TRUE.equals(req.hasPhoto());
        c.department = DEPARTMENT_FOR.getOrDefault(req.category(), "General Department");
        c.token = anon ? uniqueToken() : null;
        // Anonymous complaints are not linked to any account
        c.ownerEmail = anon ? null : jwt.getSubject();
        c.dueAt = Instant.now().plus(Duration.ofHours(48));
        addHistory(c, "Complaint received");
        complaints.save(c);

        // The token is returned only here, once
        return ResponseEntity.status(HttpStatus.CREATED).body(new Created(ComplaintView.of(c, true), c.token));
    }

    @PostMapping("/complaints/{code}/support")
    @Transactional
    public ResponseEntity<?> support(@PathVariable("code") String code, @AuthenticationPrincipal Jwt jwt) {
        Optional<Complaint> found = complaints.findByCode(code.trim().toUpperCase());
        if (found.isEmpty() || found.get().anonymous) return fail(HttpStatus.NOT_FOUND, "not_found");

        Complaint c = found.get();
        String who = jwt.getSubject();
        if (who.equals(c.ownerEmail) || c.supporters.contains(who)) {
            return fail(HttpStatus.CONFLICT, "already_reported");
        }

        c.reports += 1;
        c.supporters.add(who);
        if (c.reports >= 10) c.priority = "High";
        else if (c.reports >= 5 && "Low".equals(c.priority)) c.priority = "Medium";
        addHistory(c, "Another citizen reported the same issue (" + c.reports + " reports)");
        complaints.save(c);

        return ResponseEntity.ok(new Supported(c.reports, c.priority));
    }

    // ---------- staff actions ----------

    @PatchMapping("/complaints/{code}/status")
    @Transactional
    public ResponseEntity<?> status(@PathVariable("code") String code,
                                    @RequestBody StatusChange req,
                                    @AuthenticationPrincipal Jwt jwt) {
        Optional<Complaint> found = complaints.findByCode(code.trim().toUpperCase());
        if (found.isEmpty()) return fail(HttpStatus.NOT_FOUND, "not_found");
        Complaint c = found.get();

        boolean admin = "admin".equals(role(jwt));
        if (!admin && !c.department.equals(jwt.getClaimAsString("department"))) {
            return fail(HttpStatus.FORBIDDEN, "wrong_department");
        }
        if (req.stage() == null || req.stage() < 0 || req.stage() > 3) {
            return fail(HttpStatus.BAD_REQUEST, "invalid_stage"); // only the citizen can set Verified
        }
        if (c.stage >= 4) return fail(HttpStatus.BAD_REQUEST, "already_closed");

        String base = isBlank(req.note()) ? "Status changed to " + STAGE_NAMES[req.stage()] : req.note().trim();
        String note = base;
        c.stage = req.stage();

        if (admin && !isBlank(req.department()) && !req.department().equals(c.department)) {
            if (!VALID_DEPARTMENTS.contains(req.department())) return fail(HttpStatus.BAD_REQUEST, "invalid_department");
            c.department = req.department();
            c.officer = "Unassigned";
            note = "Reassigned to " + req.department() + ". " + base;
        } else if (!admin && "Unassigned".equals(c.officer)) {
            c.officer = jwt.getClaimAsString("name");
        }

        addHistory(c, note);
        complaints.save(c);
        return ResponseEntity.ok(ComplaintView.of(c, false));
    }

    @PostMapping("/complaints/{code}/escalate")
    @Transactional
    public ResponseEntity<?> escalate(@PathVariable("code") String code) {
        Optional<Complaint> found = complaints.findByCode(code.trim().toUpperCase());
        if (found.isEmpty()) return fail(HttpStatus.NOT_FOUND, "not_found");
        Complaint c = found.get();

        boolean overdue = c.stage < 3 && c.dueAt != null && c.dueAt.isBefore(Instant.now());
        if (!overdue) return fail(HttpStatus.BAD_REQUEST, "not_overdue");

        c.escalationLevel = Math.min(c.escalationLevel + 1, LEVELS.length - 1);
        c.priority = "High";
        c.dueAt = Instant.now().plus(Duration.ofHours(12));
        addHistory(c, "SLA missed. Escalated to " + LEVELS[c.escalationLevel] + ". New deadline: 12 hours");
        complaints.save(c);
        return ResponseEntity.ok(ComplaintView.of(c, false));
    }

    // ---------- citizen verification ----------

    @PostMapping("/complaints/{code}/confirm")
    @Transactional
    public ResponseEntity<?> confirm(@PathVariable("code") String code,
                                     @RequestHeader(value = "X-Tracking-Token", required = false) String token,
                                     @AuthenticationPrincipal Jwt jwt) {
        return respond(code, token, jwt, true);
    }

    @PostMapping("/complaints/{code}/reopen")
    @Transactional
    public ResponseEntity<?> reopen(@PathVariable("code") String code,
                                    @RequestHeader(value = "X-Tracking-Token", required = false) String token,
                                    @AuthenticationPrincipal Jwt jwt) {
        return respond(code, token, jwt, false);
    }

    private ResponseEntity<?> respond(String code, String token, Jwt jwt, boolean confirmed) {
        Optional<Complaint> found = complaints.findByCode(code.trim().toUpperCase());
        if (found.isEmpty()) return fail(HttpStatus.NOT_FOUND, "not_found");
        Complaint c = found.get();

        if (!canRespond(c, jwt, token == null ? null : token.trim().toUpperCase())) {
            return fail(HttpStatus.FORBIDDEN, "not_yours");
        }
        if (c.stage != 3) return fail(HttpStatus.BAD_REQUEST, "not_waiting_for_confirmation");

        if (confirmed) {
            c.stage = 4;
            addHistory(c, "Citizen confirmed the fix");
        } else {
            c.stage = 2;
            c.reopened += 1;
            c.dueAt = Instant.now().plus(Duration.ofHours(24));
            addHistory(c, "Citizen reported the issue is not fixed. Complaint reopened");
        }
        complaints.save(c);
        return ResponseEntity.ok(ComplaintView.of(c, true));
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}