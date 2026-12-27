package com.vips.vipsconnect.repositories;

import com.vips.vipsconnect.models.PasswordReset;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

public interface PasswordResetRepository extends JpaRepository<PasswordReset, Long> {
    Optional<PasswordReset> findByEmail(String email);

    /** Uses up one try in a single step, so many guesses at the same moment can't get around the limit. */
    @Modifying
    @Transactional
    @Query("update PasswordReset r set r.attemptsLeft = r.attemptsLeft - 1 where r.id = :id and r.attemptsLeft > 0")
    int useOneAttempt(@Param("id") Long id);
}
