package com.se100.se100backend.repository;

import com.se100.se100backend.entity.SupportProfile;
import com.se100.se100backend.enums.ProfileStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public interface SupportProfileRepository extends JpaRepository<SupportProfile, Integer> {

    @Query("""
            SELECT DISTINCT p FROM SupportProfile p
            JOIN FETCH p.student s
            JOIN FETCH p.assignedCounselor c
            WHERE p.assignedCounselor.counselorId = :counselorId
            ORDER BY p.updatedAt DESC
            """)
    List<SupportProfile> findAllByCounselorIdWithDetails(@Param("counselorId") Integer counselorId);

    @Query("""
            SELECT DISTINCT p FROM SupportProfile p
            JOIN FETCH p.student s
            JOIN FETCH p.assignedCounselor c
            WHERE p.assignedCounselor.counselorId = :counselorId AND p.status = :status
            ORDER BY p.updatedAt DESC
            """)
    List<SupportProfile> findAllByCounselorIdAndStatusWithDetails(
            @Param("counselorId") Integer counselorId,
            @Param("status") ProfileStatus status
    );

    @Query("""
            SELECT p FROM SupportProfile p
            JOIN FETCH p.student s
            JOIN FETCH p.assignedCounselor c
            WHERE p.profileId = :profileId
            """)
    Optional<SupportProfile> findByIdWithDetails(@Param("profileId") Integer profileId);

    @Query("""
            SELECT p FROM SupportProfile p
            JOIN FETCH p.student s
            JOIN FETCH p.assignedCounselor c
            WHERE s.studentId = :studentId AND p.status = :status
            ORDER BY p.receivedDate DESC
            """)
    List<SupportProfile> findByStudentIdAndStatusWithDetails(
            @Param("studentId") Integer studentId,
            @Param("status") ProfileStatus status
    );

    default Optional<SupportProfile> findFirstActiveByStudentId(Integer studentId) {
        List<SupportProfile> list = findByStudentIdAndStatusWithDetails(studentId, ProfileStatus.IN_PROGRESS);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    @Query("""
            SELECT p FROM SupportProfile p
            JOIN FETCH p.student s
            JOIN FETCH p.assignedCounselor c
            WHERE s.studentId = :studentId
            ORDER BY CASE WHEN p.status = :activeStatus THEN 0 ELSE 1 END ASC,
                     p.receivedDate DESC,
                     p.profileId DESC
            """)
    List<SupportProfile> findAllByStudentIdWithDetailsOrderByActiveFirst(
            @Param("studentId") Integer studentId,
            @Param("activeStatus") ProfileStatus activeStatus
    );

    default Optional<SupportProfile> findLatestByStudentId(Integer studentId) {
        List<SupportProfile> list = findAllByStudentIdWithDetailsOrderByActiveFirst(
                studentId, ProfileStatus.IN_PROGRESS);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.get(0));
    }

    boolean existsByStudentStudentIdAndStatus(Integer studentId, ProfileStatus status);

    boolean existsByStudentStudentIdAndAssignedCounselorCounselorId(Integer studentId, Integer counselorId);

    @Query("SELECT DISTINCT p.student.studentId FROM SupportProfile p WHERE p.assignedCounselor.counselorId = :counselorId")
    Set<Integer> findStudentIdsByCounselorId(@Param("counselorId") Integer counselorId);
}
