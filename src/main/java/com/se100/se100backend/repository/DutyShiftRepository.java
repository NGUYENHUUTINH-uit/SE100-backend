package com.se100.se100backend.repository;

import com.se100.se100backend.entity.DutyShift;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface DutyShiftRepository extends JpaRepository<DutyShift, Integer> {

    /** Ca trực đang diễn ra tại thời điểm `now` (ca mới nhất trước) */
    @Query("""
            SELECT s FROM DutyShift s JOIN FETCH s.backupCounselor
            WHERE s.startTime <= :now AND s.endTime > :now
            ORDER BY s.startTime DESC
            """)
    List<DutyShift> findCovering(@Param("now") LocalDateTime now);
}
