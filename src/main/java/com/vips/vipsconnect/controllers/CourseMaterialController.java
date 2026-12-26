package com.vips.vipsconnect.controllers;

import com.vips.vipsconnect.models.CourseMaterial;
import com.vips.vipsconnect.models.User;
import com.vips.vipsconnect.repositories.CourseMaterialRepository;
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

/** Links to notes and files. SecurityConfig lets only teachers use POST and DELETE. */
@RestController
@RequestMapping("/api/materials")
public class CourseMaterialController {

    public record MaterialRequest(String title, String subject, String fileUrl, String course, Integer semester) {
    }

    public record MaterialResponse(
            Long id, String title, String subject, String fileUrl, String course, Integer semester, boolean mine) {
    }

    private final CourseMaterialRepository repository;
    private final CurrentUserService currentUser;

    public CourseMaterialController(CourseMaterialRepository repository, CurrentUserService currentUser) {
        this.repository = repository;
        this.currentUser = currentUser;
    }

    /** Students see the files of their own class, plus old ones saved without a class. */
    @GetMapping({"", "/all"})
    public List<MaterialResponse> getAll(Authentication authentication) {
        User user = currentUser.get(authentication);
        boolean oneClass = currentUser.seesOneClassOnly(user);
        return repository.findAllByOrderByIdDesc().stream()
                .filter(material -> !oneClass || material.getCourse() == null
                        || (material.getCourse().equals(user.getCourse())
                        && user.getSemester().equals(material.getSemester())))
                .map(material -> toResponse(material, user.getEmail()))
                .toList();
    }

    @PostMapping
    public ResponseEntity<?> create(Authentication authentication, @RequestBody MaterialRequest request) {
        if (Texts.isBlank(request.title()) || Texts.isBlank(request.subject()) || Texts.isBlank(request.course())
                || request.semester() == null) {
            return ResponseEntity.badRequest().body("Please fill in every box");
        }
        if (Texts.isLongerThan(request.title(), 150) || Texts.isLongerThan(request.subject(), 150)) {
            return ResponseEntity.badRequest().body("One of the texts is too long");
        }
        if (!Texts.isWebLink(request.fileUrl())) {
            return ResponseEntity.badRequest().body("The link must start with https:// and be under 250 letters");
        }

        User teacher = currentUser.get(authentication);
        CourseMaterial material = new CourseMaterial();
        material.setTitle(request.title().trim());
        material.setSubject(request.subject().trim());
        material.setFileUrl(request.fileUrl().trim());
        material.setCourse(request.course().trim());
        material.setSemester(request.semester());
        material.setUploadedByEmail(teacher.getEmail());
        return ResponseEntity.ok(toResponse(repository.save(material), teacher.getEmail()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<?> delete(Authentication authentication, @PathVariable("id") Long id) {
        CourseMaterial material = repository.findById(id).orElse(null);
        if (material == null) {
            return ResponseEntity.ok("Deleted");
        }
        if (!authentication.getName().equals(material.getUploadedByEmail())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Only the teacher who added this can delete it");
        }
        repository.delete(material);
        return ResponseEntity.ok("Deleted");
    }

    private MaterialResponse toResponse(CourseMaterial material, String email) {
        return new MaterialResponse(
                material.getId(), material.getTitle(), material.getSubject(), material.getFileUrl(),
                material.getCourse(), material.getSemester(), email.equals(material.getUploadedByEmail()));
    }
}
