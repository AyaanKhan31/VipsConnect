package com.vips.vipsconnect.controllers;

import com.vips.vipsconnect.models.Announcement;
import com.vips.vipsconnect.models.User;
import com.vips.vipsconnect.repositories.AnnouncementRepository;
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

import java.time.LocalDateTime;
import java.util.List;

/** Notices. SecurityConfig lets only teachers use POST and DELETE. */
@RestController
@RequestMapping("/api/announcements")
public class AnnouncementController {

    public record NoticeRequest(String title, String content) {
    }

    public record NoticeResponse(
            Long id, String title, String content, LocalDateTime createdAt, String postedBy, boolean mine) {
    }

    private final AnnouncementRepository announcementRepository;
    private final CurrentUserService currentUser;

    public AnnouncementController(AnnouncementRepository announcementRepository, CurrentUserService currentUser) {
        this.announcementRepository = announcementRepository;
        this.currentUser = currentUser;
    }

    // "/all" is the address the first version of the app used.
    @GetMapping({"", "/all"})
    public List<NoticeResponse> getAll(Authentication authentication) {
        String email = authentication.getName();
        return announcementRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(notice -> toResponse(notice, email))
                .toList();
    }

    @PostMapping
    public ResponseEntity<?> create(Authentication authentication, @RequestBody NoticeRequest request) {
        if (request.title() == null || request.title().isBlank()
                || request.content() == null || request.content().isBlank()) {
            return ResponseEntity.badRequest().body("Title and message are required");
        }
        if (request.title().trim().length() > 150 || request.content().trim().length() > 4000) {
            return ResponseEntity.badRequest().body("This notice is too long");
        }

        User teacher = currentUser.get(authentication);
        Announcement notice = new Announcement();
        notice.setTitle(request.title().trim());
        notice.setContent(request.content().trim());
        notice.setCreatedAt(LocalDateTime.now(CurrentUserService.COLLEGE_ZONE));
        notice.setPostedByEmail(teacher.getEmail());
        notice.setPostedByName(teacher.getName());
        return ResponseEntity.ok(toResponse(announcementRepository.save(notice), teacher.getEmail()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(Authentication authentication, @PathVariable("id") Long id) {
        Announcement notice = announcementRepository.findById(id).orElse(null);
        if (notice == null) {
            return ResponseEntity.ok("Deleted");
        }
        if (!authentication.getName().equals(notice.getPostedByEmail())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Only the teacher who posted this can delete it");
        }
        announcementRepository.delete(notice);
        return ResponseEntity.ok("Deleted");
    }

    private NoticeResponse toResponse(Announcement notice, String email) {
        return new NoticeResponse(
                notice.getId(),
                notice.getTitle(),
                notice.getContent(),
                notice.getCreatedAt(),
                notice.getPostedByName(),
                email.equals(notice.getPostedByEmail()));
    }
}
