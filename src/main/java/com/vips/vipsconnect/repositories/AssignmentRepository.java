package com.vips.vipsconnect.repositories;

import com.vips.vipsconnect.models.Assignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface AssignmentRepository extends JpaRepository<Assignment, Long> {
    List<Assignment> findByDueAtGreaterThanEqualOrderByDueAtAsc(LocalDateTime from);

    List<Assignment> findByCourseAndSemesterAndDueAtGreaterThanEqualOrderByDueAtAsc(
            String course, Integer semester, LocalDateTime from);
}
