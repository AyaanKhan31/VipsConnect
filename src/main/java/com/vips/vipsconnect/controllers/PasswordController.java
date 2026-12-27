package com.vips.vipsconnect.controllers;

import com.vips.vipsconnect.models.PasswordReset;
import com.vips.vipsconnect.models.User;
import com.vips.vipsconnect.repositories.PasswordResetRepository;
import com.vips.vipsconnect.repositories.UserRepository;
import com.vips.vipsconnect.services.EmailService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;

/** Lets someone who forgot their password set a new one with a code sent by email. */
@RestController
public class PasswordController {

    public record ForgotRequest(String email) {
    }

    public record ResetRequest(String email, String code, String newPassword) {
    }

    private static final Duration CODE_LIFETIME = Duration.ofMinutes(15);
    private static final Duration WAIT_BETWEEN_CODES = Duration.ofMinutes(1);
    private static final int ATTEMPTS = 5;
    private static final String WRONG_CODE = "This code is wrong or too old. Ask for a new one.";

    private final UserRepository userRepository;
    private final PasswordResetRepository resetRepository;
    private final PasswordEncoder passwordEncoder;
    private final EmailService emailService;
    private final SecureRandom random = new SecureRandom();

    public PasswordController(
            UserRepository userRepository,
            PasswordResetRepository resetRepository,
            PasswordEncoder passwordEncoder,
            EmailService emailService) {
        this.userRepository = userRepository;
        this.resetRepository = resetRepository;
        this.passwordEncoder = passwordEncoder;
        this.emailService = emailService;
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<String> sendCode(@RequestBody ForgotRequest request) {
        if (Texts.isBlank(request.email())) {
            return ResponseEntity.badRequest().body("Enter your email");
        }
        if (!emailService.isReady()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body("Password reset is not set up yet. Ask the college office.");
        }

        // The answer is the same with or without an account, so nobody can use this to find out who has one.
        ResponseEntity<String> done = ResponseEntity.ok("If this email has an account, a code is on its way.");
        User user = findUser(request.email()).orElse(null);
        if (user == null) {
            return done;
        }

        Instant now = Instant.now();
        PasswordReset reset = resetRepository.findByEmail(user.getEmail()).orElseGet(PasswordReset::new);
        if (reset.getSentAt() != null && reset.getSentAt().plus(WAIT_BETWEEN_CODES).isAfter(now)) {
            return done; // A code went out less than a minute ago.
        }

        String code = String.format(Locale.ROOT, "%06d", random.nextInt(1_000_000));
        reset.setEmail(user.getEmail());
        reset.setCodeHash(passwordEncoder.encode(code));
        reset.setSentAt(now);
        reset.setExpiresAt(now.plus(CODE_LIFETIME));
        reset.setAttemptsLeft(ATTEMPTS);
        resetRepository.save(reset);

        boolean sent = emailService.send(user.getEmail(), code + " is your VIPS Connect code",
                "Hi " + user.getName() + ",\n\n"
                        + "Your code to set a new password in VIPS Connect is:\n\n" + code + "\n\n"
                        + "It works for 15 minutes. If you did not ask for this, you can ignore this email.\n\n"
                        + "VIPS Connect");
        if (!sent) {
            resetRepository.delete(reset);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body("The email could not be sent. Please try again later.");
        }
        return done;
    }

    @PostMapping("/reset-password")
    public ResponseEntity<String> resetPassword(@RequestBody ResetRequest request) {
        if (Texts.isBlank(request.email()) || Texts.isBlank(request.code())) {
            return ResponseEntity.badRequest().body("Enter the code from the email");
        }
        if (request.newPassword() == null || request.newPassword().length() < 6) {
            return ResponseEntity.badRequest().body("Use at least 6 characters for the password");
        }

        User user = findUser(request.email()).orElse(null);
        PasswordReset reset = user == null ? null : resetRepository.findByEmail(user.getEmail()).orElse(null);
        if (reset == null || Instant.now().isAfter(reset.getExpiresAt())
                || resetRepository.useOneAttempt(reset.getId()) == 0
                || !passwordEncoder.matches(request.code().trim(), reset.getCodeHash())) {
            return ResponseEntity.badRequest().body(WRONG_CODE);
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.save(user);
        resetRepository.delete(reset); // Each code works only once.
        return ResponseEntity.ok("Password changed");
    }

    private Optional<User> findUser(String email) {
        String typed = email.trim();
        Optional<User> user = userRepository.findByEmail(typed);
        // New accounts are stored in small letters.
        return user.isPresent() ? user : userRepository.findByEmail(typed.toLowerCase(Locale.ROOT));
    }
}
