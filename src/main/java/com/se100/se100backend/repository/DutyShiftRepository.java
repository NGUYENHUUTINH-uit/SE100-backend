package com.se100.se100backend.repository;

import com.se100.se100backend.entity.DutyShift;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface DutyShiftRepository extends JpaRepository<DutyShift, Integer> {

    /** Ca trực đang diễn ra tại thời điểm `now` (ca mới nhất trước) */
    @Query("""
            SELECT s FROM DutyShift s
            JOIN FETCH s.primaryCounselor pc
            LEFT JOIN FETCH pc.user
            JOIN FETCH s.backupCounselor bc
            LEFT JOIN FETCH bc.user
            LEFT JOIN FETCH s.escalationContact
            WHERE s.startTime <= :now AND s.endTime > :now
            ORDER BY s.startTime DESC
            """)
    List<DutyShift> findCovering(@Param("now") LocalDateTime now);

    @Query("""
            SELECT s FROM DutyShift s
            JOIN FETCH s.primaryCounselor pc
            LEFT JOIN FETCH pc.user
            JOIN FETCH s.backupCounselor bc
            LEFT JOIN FETCH bc.user
            LEFT JOIN FETCH s.escalationContact
            WHERE s.shiftId = :shiftId
            """)
    Optional<DutyShift> findByIdWithDetails(@Param("shiftId") Integer shiftId);

    @Query("""
            SELECT s FROM DutyShift s
            JOIN FETCH s.primaryCounselor pc
            LEFT JOIN FETCH pc.user
            JOIN FETCH s.backupCounselor bc
            LEFT JOIN FETCH bc.user
            LEFT JOIN FETCH s.escalationContact
            WHERE s.shiftDate >= :fromDate AND s.shiftDate <= :toDate
            ORDER BY s.startTime ASC
            """)
    List<DutyShift> findInDateRange(@Param("fromDate") LocalDate fromDate,
                                    @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT s FROM DutyShift s
            JOIN FETCH s.primaryCounselor pc
            JOIN FETCH s.backupCounselor bc
            WHERE s.shiftDate >= :fromDate AND s.shiftDate <= :toDate
              AND (pc.counselorId = :counselorId OR bc.counselorId = :counselorId)
            ORDER BY s.startTime ASC
            """)
    List<DutyShift> findForCounselorInDateRange(@Param("counselorId") Integer counselorId,
                                                @Param("fromDate") LocalDate fromDate,
                                                @Param("toDate") LocalDate toDate);

    @Query("""
            SELECT COUNT(s) > 0 FROM DutyShift s
            WHERE s.startTime < :endTime AND s.endTime > :startTime
              AND (:excludeShiftId IS NULL OR s.shiftId <> :excludeShiftId)
            """)
    boolean existsOverlap(@Param("startTime") LocalDateTime startTime,
                          @Param("endTime") LocalDateTime endTime,
                          @Param("excludeShiftId") Integer excludeShiftId);

    @Query("""
            SELECT COUNT(s) FROM DutyShift s
            WHERE s.endTime > :now
              AND (s.primaryCounselor.counselorId = :counselorId OR s.backupCounselor.counselorId = :counselorId)
            """)
    long countUpcomingByCounselor(@Param("counselorId") Integer counselorId, @Param("now") LocalDateTime now);
}
