package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.SupportRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SupportRequestRepository extends JpaRepository<SupportRequest, Integer> {

    List<SupportRequest> findAllByStudentOrderByCreatedAtDesc(Student student);

    boolean existsByRequestCode(String requestCode);

    Optional<SupportRequest> findByRequestCode(String requestCode);
}

