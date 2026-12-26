package com.vips.vipsconnect.repositories;

import com.vips.vipsconnect.models.CourseMaterial;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CourseMaterialRepository extends JpaRepository<CourseMaterial, Long> {
    List<CourseMaterial> findAllByOrderByIdDesc();
}
