package com.resolveit.resolveit_backend;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/complaints")
public class ComplaintController {

    private final ComplaintRespository complaints;

    public ComplaintController(ComplaintRespository complaints) {
        this.complaints = complaints;
    }

    @GetMapping
    public List<Complaint> all() {
        return complaints.findAll();
    }
}