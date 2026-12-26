package com.vips.vipsconnect.repositories;

import com.vips.vipsconnect.models.LeaveRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {
    List<LeaveRequest> findByStudentEmailOrderByCreatedAtDesc(String studentEmail);

    List<LeaveRequest> findAllByOrderByCreatedAtDesc();
}
