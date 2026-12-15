package com.resolveit.resolveit_backend;

import java.time.Duration;
import java.time.Instant;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DataSeeder implements CommandLineRunner {

    private final UserRepository users;
    private final ComplaintRespository complaints;

    public DataSeeder(UserRepository users, ComplaintRespository complaints) {
        this.users = users;
        this.complaints = complaints;
    }

    @Override
    public void run(String... args) {
        if (users.count() > 0) return; // already seeded

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String pw = encoder.encode("1234");

        user("Demo Citizen", "citizen@demo.com", pw, "citizen", null);
        user("R. Kumar", "officer@demo.com", pw, "officer", "Electricity Department");
        user("S. Meena", "meena@demo.com", pw, "officer", "Sanitation Department");
        user("T. Lakshmi", "water@demo.com", pw, "officer", "Water Department");
        user("A. Prakash", "roads@demo.com", pw, "officer", "Roads Department");
        user("Admin", "admin@demo.com", pw, "admin", null);

        seed("RI-1024", "Streetlight not working on 4th Cross Street", "Streetlight", "High",
                "4th Cross Street, Adyar", 13.0067, 80.257, "Electricity Department", "R. Kumar",
                2, 1, 10, "citizen@demo.com");
        seed("RI-1025", "Garbage not collected for 3 days", "Garbage & Sanitation", "Medium",
                "Gandhi Road, T. Nagar", 13.0418, 80.2341, "Sanitation Department", "S. Meena",
                3, 1, 4, "citizen@demo.com");
        seed("RI-1026", "Pothole near bus stop", "Roads & Potholes", "Low",
                "Main Road, Velachery", 12.9815, 80.218, "Roads Department", "A. Prakash",
                4, 1, -2, "citizen@demo.com");
        seed("RI-1027", "Water pipe leaking on main road", "Water Supply", "High",
                "Mount Road, Guindy", 13.0067, 80.2206, "Water Department", "T. Lakshmi",
                0, 14, 20, null);
        seed("RI-1028", "Power cut every evening", "Electricity", "Medium",
                "Lake View Colony", 13.085, 80.2101, "Electricity Department", "R. Kumar",
                1, 5, -3, null);
        seed("RI-1029", "Overflowing drain near school", "Garbage & Sanitation", "High",
                "School Road, Tambaram", 12.9249, 80.1, "Sanitation Department", "S. Meena",
                2, 9, 6, null);
    }

    private void user(String name, String email, String password, String role, String dept) {
        User u = new User();
        u.name = name;
        u.email = email;
        u.password = password;
        u.role = role;
        u.department = dept;
        users.save(u);
    }

    private void seed(String code, String title, String category, String priority,
                      String location, double lat, double lng, String dept, String officer,
                      int stage, int reports, int dueInHours, String ownerEmail) {
        Complaint c = new Complaint();
        c.code = code;
        c.title = title;
        c.category = category;
        c.priority = priority;
        c.location = location;
        c.latitude = lat;
        c.longitude = lng;
        c.department = dept;
        c.officer = officer;
        c.stage = stage;
        c.reports = reports;
        c.ownerEmail = ownerEmail;
        c.dueAt = Instant.now().plus(Duration.ofHours(dueInHours));

        String[] notes = {
            "Complaint received",
            "Assigned to " + dept,
            "Status changed to In Progress",
            "Marked as fixed",
            "Citizen confirmed the fix"
        };
        for (int s = 0; s <= stage; s++) {
            c.history.add(new ComplaintUpdate(c, s, notes[s],
                    Instant.now().minus(Duration.ofHours((stage - s) * 6L + 1))));
        }
        complaints.save(c);
    }
}