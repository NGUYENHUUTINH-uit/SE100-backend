package com.se100.se100backend.repository;

import com.se100.se100backend.entity.StudentRoster;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface StudentRosterRepository extends JpaRepository<StudentRoster, Integer> {

    Optional<StudentRoster> findByStudentCodeAndSchoolEmailIgnoreCase(String studentCode, String schoolEmail);

    boolean existsByStudentCode(String studentCode);

    boolean existsBySchoolEmail(String schoolEmail);
}
