package com.vips.vipsconnect.services;

import com.vips.vipsconnect.models.User;
import com.vips.vipsconnect.repositories.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.time.ZoneId;

/** Finds the account behind the login token of a request. */
@Service
public class CurrentUserService {

    /** Render runs on UTC, so dates always use the college's own time zone. */
    public static final ZoneId COLLEGE_ZONE = ZoneId.of("Asia/Kolkata");

    private final UserRepository userRepository;

    public CurrentUserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public User get(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
    }

    /** Students see only their own class. Teachers see every class. */
    public boolean seesOneClassOnly(User user) {
        return !"TEACHER".equals(user.getRole())
                && user.getCourse() != null
                && user.getSemester() != null;
    }
}
