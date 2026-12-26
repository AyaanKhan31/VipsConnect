package com.vips.vipsconnect.controllers;

import com.vips.vipsconnect.models.Event;
import com.vips.vipsconnect.models.User;
import com.vips.vipsconnect.repositories.EventRepository;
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

/** College events. SecurityConfig lets only teachers use POST and DELETE. */
@RestController
@RequestMapping("/api/events")
public class EventController {

    public record EventRequest(String title, String description, String place, LocalDateTime eventDate) {
    }

    public record EventResponse(
            Long id, String title, String description, String place, LocalDateTime eventDate, boolean mine) {
    }

    private final EventRepository repository;
    private final CurrentUserService currentUser;

    public EventController(EventRepository repository, CurrentUserService currentUser) {
        this.repository = repository;
        this.currentUser = currentUser;
    }

    /** Events from today onwards, the nearest one first. */
    @GetMapping({"", "/all"})
    public List<EventResponse> getUpcoming(Authentication authentication) {
        LocalDateTime today = LocalDate.now(CurrentUserService.COLLEGE_ZONE).atStartOfDay();
        return repository.findByEventDateGreaterThanEqualOrderByEventDateAsc(today).stream()
                .map(event -> toResponse(event, authentication.getName()))
                .toList();
    }

    @PostMapping
    public ResponseEntity<?> create(Authentication authentication, @RequestBody EventRequest request) {
        if (Texts.isBlank(request.title()) || request.eventDate() == null) {
            return ResponseEntity.badRequest().body("Title and date are required");
        }
        if (Texts.isLongerThan(request.title(), 150) || Texts.isLongerThan(request.description(), 250)
                || Texts.isLongerThan(request.place(), 100)) {
            return ResponseEntity.badRequest().body("One of the texts is too long");
        }

        User teacher = currentUser.get(authentication);
        Event event = new Event();
        event.setTitle(request.title().trim());
        event.setDescription(Texts.clean(request.description()));
        event.setPlace(Texts.clean(request.place()));
        event.setEventDate(request.eventDate());
        event.setCreatedByEmail(teacher.getEmail());
        return ResponseEntity.ok(toResponse(repository.save(event), teacher.getEmail()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(Authentication authentication, @PathVariable("id") Long id) {
        Event event = repository.findById(id).orElse(null);
        if (event == null) {
            return ResponseEntity.ok("Deleted");
        }
        if (!authentication.getName().equals(event.getCreatedByEmail())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Only the teacher who added this can delete it");
        }
        repository.delete(event);
        return ResponseEntity.ok("Deleted");
    }

    private EventResponse toResponse(Event event, String email) {
        return new EventResponse(
                event.getId(), event.getTitle(), event.getDescription(), event.getPlace(), event.getEventDate(),
                email.equals(event.getCreatedByEmail()));
    }
}
