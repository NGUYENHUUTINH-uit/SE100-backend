package com.se100.se100backend.repository;

import com.se100.se100backend.entity.CounselingSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CounselingSessionRepository extends JpaRepository<CounselingSession, Integer> {

    @Query("""
            SELECT cs FROM CounselingSession cs
            JOIN FETCH cs.appointment a
            JOIN FETCH cs.createdBy cb
            WHERE cs.profile.profileId = :profileId AND cs.deletedAt IS NULL
            ORDER BY cs.sessionTime DESC
            """)
    List<CounselingSession> findAllByProfileIdWithDetails(@Param("profileId") Integer profileId);

    @Query("""
            SELECT cs FROM CounselingSession cs
            WHERE cs.student.studentId = :studentId AND cs.deletedAt IS NULL
            ORDER BY cs.sessionTime DESC
            """)
    List<CounselingSession> findAllActiveByStudentId(@Param("studentId") Integer studentId);
}
