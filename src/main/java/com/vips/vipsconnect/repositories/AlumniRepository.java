package com.vips.vipsconnect.repositories;

import com.vips.vipsconnect.models.Alumni;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AlumniRepository extends JpaRepository<Alumni, Long> {
    List<Alumni> findAllByOrderByGraduationYearDescNameAsc();
}
