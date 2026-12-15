package com.resolveit.resolveit_backend;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComplaintRespository extends JpaRepository<Complaint, Long> {
    Optional<Complaint> findByCode(String code);
    Optional<Complaint> findByToken(String token);
    List<Complaint> findByOwnerEmail(String ownerEmail);
    List<Complaint> findByDepartment(String department);
    List<Complaint> findByStageLessThanAndDueAtBefore(int stage, Instant time);
}