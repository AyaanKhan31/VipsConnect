package com.vips.vipsconnect.controllers;

import com.vips.vipsconnect.models.LeaveRequest;
import com.vips.vipsconnect.models.LeaveStatus;
import com.vips.vipsconnect.models.User;
import com.vips.vipsconnect.repositories.LeaveRequestRepository;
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
import java.time.temporal.ChronoUnit;
import java.util.List;

/** Students ask for leave here. SecurityConfig lets only teachers decide. */
@RestController
@RequestMapping("/api/leaves")
public class LeaveController {

    public record NewLeave(String reason, LocalDate fromDate, LocalDate toDate, String letter) {
    }

    public record Decision(boolean approve) {
    }

    public record LeaveResponse(
            Long id, String studentName, String course, Integer semester, String reason,
            LocalDate fromDate, LocalDate toDate, String letter, LeaveStatus status,
            LocalDateTime createdAt, String decidedBy) {
    }

    private final LeaveRequestRepository leaveRepository;
    private final CurrentUserService currentUser;

    public LeaveController(LeaveRequestRepository leaveRepository, CurrentUserService currentUser) {
        this.leaveRepository = leaveRepository;
        this.currentUser = currentUser;
    }

    /** Teachers see every request. Students see only their own. */
    @GetMapping
    public List<LeaveResponse> getAll(Authentication authentication) {
        User user = currentUser.get(authentication);
        List<LeaveRequest> leaves = isTeacher(user)
                ? leaveRepository.findAllByOrderByCreatedAtDesc()
                : leaveRepository.findByStudentEmailOrderByCreatedAtDesc(user.getEmail());
        return leaves.stream().map(this::toResponse).toList();
    }

    @PostMapping
    public ResponseEntity<?> create(Authentication authentication, @RequestBody NewLeave request) {
        User student = currentUser.get(authentication);
        if (isTeacher(student)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Only students can ask for leave");
        }
        if (request.reason() == null || request.reason().isBlank()
                || request.letter() == null || request.letter().isBlank()
                || request.fromDate() == null || request.toDate() == null) {
            return ResponseEntity.badRequest().body("Please fill in every box");
        }
        if (request.toDate().isBefore(request.fromDate())) {
            return ResponseEntity.badRequest().body("The last day is before the first day");
        }
        if (ChronoUnit.DAYS.between(request.fromDate(), request.toDate()) > 60) {
            return ResponseEntity.badRequest().body("Leave can be 60 days at most");
        }
        if (request.reason().trim().length() > 200 || request.letter().trim().length() > 4000) {
            return ResponseEntity.badRequest().body("This letter is too long");
        }

        LeaveRequest leave = new LeaveRequest();
        leave.setStudentEmail(student.getEmail());
        leave.setStudentName(student.getName());
        leave.setCourse(student.getCourse());
        leave.setSemester(student.getSemester());
        leave.setReason(request.reason().trim());
        leave.setFromDate(request.fromDate());
        leave.setToDate(request.toDate());
        leave.setLetter(request.letter().trim());
        leave.setStatus(LeaveStatus.WAITING);
        leave.setCreatedAt(LocalDateTime.now(CurrentUserService.COLLEGE_ZONE));
        return ResponseEntity.ok(toResponse(leaveRepository.save(leave)));
    }

    @PostMapping("/{id}/decision")
    public ResponseEntity<?> decide(
            Authentication authentication, @PathVariable("id") Long id, @RequestBody Decision decision) {
        LeaveRequest leave = leaveRepository.findById(id).orElse(null);
        if (leave == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body("The student took this request back");
        }
        if (leave.getStatus() != LeaveStatus.WAITING) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("This request was already answered");
        }
        User teacher = currentUser.get(authentication);
        leave.setStatus(decision.approve() ? LeaveStatus.APPROVED : LeaveStatus.REJECTED);
        leave.setDecidedByName(teacher.getName());
        leave.setDecidedAt(LocalDateTime.now(CurrentUserService.COLLEGE_ZONE));
        return ResponseEntity.ok(toResponse(leaveRepository.save(leave)));
    }

    /** A student can take back a request until a teacher answers it. */
    @DeleteMapping("/{id}")
    public ResponseEntity<?> takeBack(Authentication authentication, @PathVariable("id") Long id) {
        LeaveRequest leave = leaveRepository.findById(id).orElse(null);
        if (leave == null) {
            return ResponseEntity.ok("Deleted");
        }
        if (!authentication.getName().equals(leave.getStudentEmail())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("This is not your request");
        }
        if (leave.getStatus() != LeaveStatus.WAITING) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body("This request was already answered");
        }
        leaveRepository.delete(leave);
        return ResponseEntity.ok("Deleted");
    }

    private boolean isTeacher(User user) {
        return "TEACHER".equals(user.getRole());
    }

    private LeaveResponse toResponse(LeaveRequest leave) {
        return new LeaveResponse(
                leave.getId(), leave.getStudentName(), leave.getCourse(), leave.getSemester(), leave.getReason(),
                leave.getFromDate(), leave.getToDate(), leave.getLetter(), leave.getStatus(),
                leave.getCreatedAt(), leave.getDecidedByName());
    }
}
