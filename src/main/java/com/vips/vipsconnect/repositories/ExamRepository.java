package com.vips.vipsconnect.repositories;

import com.vips.vipsconnect.models.Exam;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface ExamRepository extends JpaRepository<Exam, Long> {
    List<Exam> findByExamDateGreaterThanEqualOrderByExamDateAscStartTimeAsc(LocalDate from);

    List<Exam> findByCourseAndSemesterAndExamDateGreaterThanEqualOrderByExamDateAscStartTimeAsc(
            String course, Integer semester, LocalDate from);
}
