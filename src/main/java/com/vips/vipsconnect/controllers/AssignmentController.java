package com.vips.vipsconnect.controllers;

import com.vips.vipsconnect.models.Assignment;
import com.vips.vipsconnect.models.User;
import com.vips.vipsconnect.repositories.AssignmentRepository;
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
import java.time.LocalDateTime;
import java.util.List;

/** Due dates. SecurityConfig lets only teachers use POST and DELETE. */
@RestController
@RequestMapping("/api/assignments")
public class AssignmentController {

    public record AssignmentRequest(String title, LocalDateTime dueAt, String course, Integer semester) {
    }

    public record AssignmentResponse(
            Long id, String title, LocalDateTime dueAt, String course, Integer semester, boolean mine) {
    }

    private final AssignmentRepository assignmentRepository;
    private final CurrentUserService currentUser;

    public AssignmentController(AssignmentRepository assignmentRepository, CurrentUserService currentUser) {
        this.assignmentRepository = assignmentRepository;
        this.currentUser = currentUser;
    }

    /** Everything due today or later, the nearest one first. */
    @GetMapping
    public List<AssignmentResponse> getUpcoming(Authentication authentication) {
        User user = currentUser.get(authentication);
        LocalDateTime today = LocalDate.now(CurrentUserService.COLLEGE_ZONE).atStartOfDay();
        List<Assignment> assignments = currentUser.seesOneClassOnly(user)
                ? assignmentRepository.findByCourseAndSemesterAndDueAtGreaterThanEqualOrderByDueAtAsc(
                        user.getCourse(), user.getSemester(), today)
                : assignmentRepository.findByDueAtGreaterThanEqualOrderByDueAtAsc(today);
        return assignments.stream().map(item -> toResponse(item, user.getEmail())).toList();
    }

    @PostMapping
    public ResponseEntity<?> create(Authentication authentication, @RequestBody AssignmentRequest request) {
        if (request.title() == null || request.title().isBlank() || request.dueAt() == null
                || request.course() == null || request.course().isBlank() || request.semester() == null) {
            return ResponseEntity.badRequest().body("Please fill in every box");
        }
        if (request.title().trim().length() > 150) {
            return ResponseEntity.badRequest().body("The title is too long");
        }

        User teacher = currentUser.get(authentication);
        Assignment item = new Assignment();
        item.setTitle(request.title().trim());
        item.setDueAt(request.dueAt());
        item.setCourse(request.course().trim());
        item.setSemester(request.semester());
        item.setCreatedByEmail(teacher.getEmail());
        return ResponseEntity.ok(toResponse(assignmentRepository.save(item), teacher.getEmail()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(Authentication authentication, @PathVariable("id") Long id) {
        Assignment item = assignmentRepository.findById(id).orElse(null);
        if (item == null) {
            return ResponseEntity.ok("Deleted");
        }
        if (!authentication.getName().equals(item.getCreatedByEmail())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Only the teacher who added this can delete it");
        }
        assignmentRepository.delete(item);
        return ResponseEntity.ok("Deleted");
    }

    private AssignmentResponse toResponse(Assignment item, String email) {
        return new AssignmentResponse(
                item.getId(), item.getTitle(), item.getDueAt(), item.getCourse(), item.getSemester(),
                email.equals(item.getCreatedByEmail()));
    }
}
