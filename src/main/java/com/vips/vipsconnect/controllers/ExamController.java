package com.vips.vipsconnect.controllers;

import com.vips.vipsconnect.models.Exam;
import com.vips.vipsconnect.models.User;
import com.vips.vipsconnect.repositories.ExamRepository;
import com.vips.vipsconnect.services.CurrentUserService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

/** The datesheet. SecurityConfig lets only teachers use POST and DELETE. */
@RestController
@RequestMapping("/api/exams")
public class ExamController {

    public record ExamRequest(
            String subject, LocalDate examDate, LocalTime startTime, LocalTime endTime,
            String course, Integer semester) {
    }

    public record ExamResponse(
            Long id, String subject, LocalDate examDate, LocalTime startTime, LocalTime endTime,
            String course, Integer semester, boolean mine) {
    }

    private final ExamRepository examRepository;
    private final CurrentUserService currentUser;

    public ExamController(ExamRepository examRepository, CurrentUserService currentUser) {
        this.examRepository = examRepository;
        this.currentUser = currentUser;
    }

    /** Exams from today onwards, the nearest one first. */
    @GetMapping
    public List<ExamResponse> getUpcoming(Authentication authentication) {
        User user = currentUser.get(authentication);
        LocalDate today = LocalDate.now(CurrentUserService.COLLEGE_ZONE);
        List<Exam> exams = currentUser.seesOneClassOnly(user)
                ? examRepository.findByCourseAndSemesterAndExamDateGreaterThanEqualOrderByExamDateAscStartTimeAsc(
                        user.getCourse(), user.getSemester(), today)
                : examRepository.findByExamDateGreaterThanEqualOrderByExamDateAscStartTimeAsc(today);
        return exams.stream().map(exam -> toResponse(exam, user.getEmail())).toList();
    }

    @PostMapping
    public ResponseEntity<?> create(Authentication authentication, @RequestBody ExamRequest request) {
        if (request.subject() == null || request.subject().isBlank()
                || request.examDate() == null || request.startTime() == null || request.endTime() == null
                || request.course() == null || request.course().isBlank() || request.semester() == null) {
            return ResponseEntity.badRequest().body("Please fill in every box");
        }
        if (request.subject().trim().length() > 150) {
            return ResponseEntity.badRequest().body("The subject name is too long");
        }
        if (!request.endTime().isAfter(request.startTime())) {
            return ResponseEntity.badRequest().body("The exam must end after it starts");
        }

        User teacher = currentUser.get(authentication);
        Exam exam = new Exam();
        exam.setSubject(request.subject().trim());
        exam.setExamDate(request.examDate());
        exam.setStartTime(request.startTime());
        exam.setEndTime(request.endTime());
        exam.setCourse(request.course().trim());
        exam.setSemester(request.semester());
        exam.setCreatedByEmail(teacher.getEmail());
        return ResponseEntity.ok(toResponse(examRepository.save(exam), teacher.getEmail()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(Authentication authentication, @PathVariable("id") Long id) {
        Exam exam = examRepository.findById(id).orElse(null);
        if (exam == null) {
            return ResponseEntity.ok("Deleted");
        }
        if (!authentication.getName().equals(exam.getCreatedByEmail())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Only the teacher who added this can delete it");
        }
        examRepository.delete(exam);
        return ResponseEntity.ok("Deleted");
    }

    private ExamResponse toResponse(Exam exam, String email) {
        return new ExamResponse(
                exam.getId(), exam.getSubject(), exam.getExamDate(), exam.getStartTime(), exam.getEndTime(),
                exam.getCourse(), exam.getSemester(), email.equals(exam.getCreatedByEmail()));
    }
}
