package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Student;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface StudentRepository extends JpaRepository<Student, Integer> {

    @Query("SELECT s FROM Student s JOIN FETCH s.user WHERE s.studentCode = :studentCode AND s.deletedAt IS NULL")
    Optional<Student> findActiveByStudentCode(@Param("studentCode") String studentCode);

    @Query("SELECT s FROM Student s JOIN FETCH s.user WHERE LOWER(s.email) = LOWER(:email) AND s.deletedAt IS NULL")
    Optional<Student> findActiveByEmail(@Param("email") String email);

    Optional<Student> findByStudentCode(String studentCode);

    Optional<Student> findByEmail(String email);

    Optional<Student> findByEmailIgnoreCase(String email);

    boolean existsByStudentCode(String studentCode);

    boolean existsByEmail(String email);
}
