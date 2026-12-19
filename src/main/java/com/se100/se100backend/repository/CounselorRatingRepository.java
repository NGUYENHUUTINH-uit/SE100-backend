package com.se100.se100backend.repository;

import com.se100.se100backend.entity.CounselorRating;
import com.se100.se100backend.enums.RatingTargetType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface CounselorRatingRepository extends JpaRepository<CounselorRating, Integer> {

    interface CounselorAggregate {
        Integer getCounselorId();
        Double getAverageRating();
        Long getRatingCount();
    }

    interface StarCount {
        Integer getStars();
        Long getCnt();
    }

    boolean existsByStudentStudentIdAndTargetTypeAndTargetIdAndDeletedAtIsNull(
            Integer studentId, RatingTargetType targetType, Integer targetId);

    Optional<CounselorRating> findByStudentStudentIdAndTargetTypeAndTargetIdAndDeletedAtIsNull(
            Integer studentId, RatingTargetType targetType, Integer targetId);

    @Query("""
            SELECT r FROM CounselorRating r
            JOIN FETCH r.counselor c
            JOIN FETCH r.student s
            WHERE r.student.studentId = :studentId AND r.deletedAt IS NULL
            ORDER BY r.createdAt DESC, r.ratingId DESC
            """)
    List<CounselorRating> findAllByStudentId(@Param("studentId") Integer studentId);

    @Query("""
            SELECT r FROM CounselorRating r
            WHERE r.student.studentId = :studentId
              AND r.targetType = :targetType
              AND r.targetId IN :targetIds
              AND r.deletedAt IS NULL
            """)
    List<CounselorRating> findByStudentAndTargets(
            @Param("studentId") Integer studentId,
            @Param("targetType") RatingTargetType targetType,
            @Param("targetIds") Collection<Integer> targetIds);

    @Query("""
            SELECT r FROM CounselorRating r
            JOIN FETCH r.student s
            JOIN FETCH r.counselor c
            WHERE r.counselor.counselorId = :counselorId AND r.deletedAt IS NULL
            ORDER BY r.createdAt DESC, r.ratingId DESC
            """)
    List<CounselorRating> findAllByCounselorIdWithStudent(@Param("counselorId") Integer counselorId);

    @Query("""
            SELECT r.counselor.counselorId AS counselorId,
                   AVG(r.stars * 1.0) AS averageRating,
                   COUNT(r) AS ratingCount
            FROM CounselorRating r
            WHERE r.counselor.counselorId IN :counselorIds AND r.deletedAt IS NULL
            GROUP BY r.counselor.counselorId
            """)
    List<CounselorAggregate> findAggregatesByCounselorIds(@Param("counselorIds") Collection<Integer> counselorIds);

    @Query("""
            SELECT r.stars AS stars, COUNT(r) AS cnt
            FROM CounselorRating r
            WHERE r.counselor.counselorId = :counselorId AND r.deletedAt IS NULL
            GROUP BY r.stars
            """)
    List<StarCount> findStarDistributionByCounselorId(@Param("counselorId") Integer counselorId);
}
