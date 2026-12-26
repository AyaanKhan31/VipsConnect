package com.vips.vipsconnect.controllers;

import com.vips.vipsconnect.models.Alumni;
import com.vips.vipsconnect.models.User;
import com.vips.vipsconnect.repositories.AlumniRepository;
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

import java.util.List;

/** Former students. SecurityConfig lets only teachers use POST and DELETE. */
@RestController
@RequestMapping("/api/alumni")
public class AlumniController {

    public record AlumniRequest(String name, Integer graduationYear, String work, String profileLink) {
    }

    public record AlumniResponse(
            Long id, String name, int graduationYear, String work, String profileLink, boolean mine) {
    }

    private final AlumniRepository repository;
    private final CurrentUserService currentUser;

    public AlumniController(AlumniRepository repository, CurrentUserService currentUser) {
        this.repository = repository;
        this.currentUser = currentUser;
    }

    @GetMapping({"", "/all"})
    public List<AlumniResponse> getAll(Authentication authentication) {
        return repository.findAllByOrderByGraduationYearDescNameAsc().stream()
                .map(person -> toResponse(person, authentication.getName()))
                .toList();
    }

    @PostMapping
    public ResponseEntity<?> create(Authentication authentication, @RequestBody AlumniRequest request) {
        if (Texts.isBlank(request.name()) || request.graduationYear() == null) {
            return ResponseEntity.badRequest().body("Name and year are required");
        }
        if (request.graduationYear() < 1980 || request.graduationYear() > 2100) {
            return ResponseEntity.badRequest().body("Check the year");
        }
        if (Texts.isLongerThan(request.name(), 100) || Texts.isLongerThan(request.work(), 150)) {
            return ResponseEntity.badRequest().body("One of the texts is too long");
        }
        if (!Texts.isBlank(request.profileLink()) && !Texts.isWebLink(request.profileLink())) {
            return ResponseEntity.badRequest().body("The link must start with https:// and be under 250 letters");
        }

        User teacher = currentUser.get(authentication);
        Alumni person = new Alumni();
        person.setName(request.name().trim());
        person.setGraduationYear(request.graduationYear());
        person.setWork(Texts.clean(request.work()));
        person.setProfileLink(Texts.clean(request.profileLink()));
        person.setCreatedByEmail(teacher.getEmail());
        return ResponseEntity.ok(toResponse(repository.save(person), teacher.getEmail()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(Authentication authentication, @PathVariable("id") Long id) {
        Alumni person = repository.findById(id).orElse(null);
        if (person == null) {
            return ResponseEntity.ok("Deleted");
        }
        if (!authentication.getName().equals(person.getCreatedByEmail())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Only the teacher who added this can delete it");
        }
        repository.delete(person);
        return ResponseEntity.ok("Deleted");
    }

    private AlumniResponse toResponse(Alumni person, String email) {
        return new AlumniResponse(
                person.getId(), person.getName(), person.getGraduationYear(), person.getWork(),
                person.getProfileLink(), email.equals(person.getCreatedByEmail()));
    }
}
