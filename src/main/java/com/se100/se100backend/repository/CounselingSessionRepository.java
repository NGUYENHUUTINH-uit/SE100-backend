package com.se100.se100backend.repository;

import com.se100.se100backend.entity.CounselingSession;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CounselingSessionRepository extends JpaRepository<CounselingSession, Integer> {

    @Query("""
            SELECT cs FROM CounselingSession cs
            JOIN FETCH cs.appointment a
            JOIN FETCH cs.profile p
            JOIN FETCH cs.student s
            JOIN FETCH cs.createdBy cb
            LEFT JOIN FETCH cs.followUpAppointment fu
            WHERE a.appointmentId = :appointmentId AND cs.deletedAt IS NULL
            """)
    Optional<CounselingSession> findByAppointmentIdWithDetails(@Param("appointmentId") Integer appointmentId);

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

    /** Phiên gần nhất của từng hồ sơ (SE1-48): [profileId, MAX(sessionTime)] */
    @Query("""
            SELECT s.profile.profileId, MAX(s.sessionTime) FROM CounselingSession s
            WHERE s.deletedAt IS NULL AND s.profile.profileId IN :profileIds
            GROUP BY s.profile.profileId
            """)
    List<Object[]> findLastSessionTimeByProfileIds(@Param("profileIds") java.util.Collection<Integer> profileIds);
}
