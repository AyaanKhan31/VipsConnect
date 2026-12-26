package com.vips.vipsconnect.controllers;

import com.vips.vipsconnect.models.LoginUser;
import com.vips.vipsconnect.models.SignUpRequest;
import com.vips.vipsconnect.models.User;
import com.vips.vipsconnect.repositories.UserRepository;
import com.vips.vipsconnect.security.JwtTokenProvider;
import com.vips.vipsconnect.services.AuthenticationService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

@RestController
@CrossOrigin(origins = "*")
public class AuthController {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationService authenticationService;
    private final JwtTokenProvider jwtTokenProvider;
    private final String teacherCode;

    public AuthController(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationService authenticationService,
            JwtTokenProvider jwtTokenProvider,
            // Empty when it is not set, and then nobody can sign up as a teacher.
            @Value("${TEACHER_CODE:}") String teacherCode) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationService = authenticationService;
        this.jwtTokenProvider = jwtTokenProvider;
        this.teacherCode = teacherCode;
    }

    @PostMapping("/signup")
    public ResponseEntity<String> signUp(@RequestBody SignUpRequest request) {
        if (isBlank(request.name()) || isBlank(request.email()) || isBlank(request.password())) {
            return ResponseEntity.badRequest().body("Name, email and password are required");
        }

        boolean isTeacher = "TEACHER".equalsIgnoreCase(request.role());
        if (isTeacher && !isCorrectTeacherCode(request.teacherCode())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body("Wrong teacher code");
        }

        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.findByEmail(email).isPresent()) {
            return ResponseEntity.badRequest().body("User already exists");
        }

        User user = new User();
        user.setName(request.name().trim());
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(request.password()));
        user.setRole(isTeacher ? "TEACHER" : "STUDENT");
        if (!isTeacher) {
            user.setCourse(request.course());
            user.setSemester(request.semester());
        }

        try {
            userRepository.save(user);
        } catch (DataIntegrityViolationException e) {
            // Two requests with the same email arrived at the same moment.
            return ResponseEntity.badRequest().body("User already exists");
        }
        return ResponseEntity.ok("User registered successfully!");
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody LoginUser request) {
        if (isBlank(request.getEmail()) || isBlank(request.getPassword())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid credentials");
        }

        String email = request.getEmail().trim();
        User user = authenticationService.login(email, request.getPassword());
        if (user == null) {
            // New accounts are stored in small letters.
            user = authenticationService.login(email.toLowerCase(Locale.ROOT), request.getPassword());
        }
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid credentials");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("token", jwtTokenProvider.generateToken(user.getEmail(), user.getRole()));
        body.put("email", user.getEmail());
        body.put("role", user.getRole());
        body.put("name", user.getName());
        body.put("course", user.getCourse());
        body.put("semester", user.getSemester());
        return ResponseEntity.ok(body);
    }

    private boolean isCorrectTeacherCode(String typed) {
        if (isBlank(teacherCode) || typed == null) {
            return false;
        }
        return MessageDigest.isEqual(
                teacherCode.trim().getBytes(StandardCharsets.UTF_8),
                typed.trim().getBytes(StandardCharsets.UTF_8));
    }

    private static boolean isBlank(String text) {
        return text == null || text.isBlank();
    }
}
