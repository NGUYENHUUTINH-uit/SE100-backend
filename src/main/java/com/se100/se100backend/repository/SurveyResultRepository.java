package com.se100.se100backend.repository;

import com.se100.se100backend.entity.SurveyResult;
import com.se100.se100backend.enums.SurveyResultStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

@Repository
public interface SurveyResultRepository extends JpaRepository<SurveyResult, Integer> {

    Optional<SurveyResult> findByResultIdAndDeletedAtIsNull(Integer resultId);

    List<SurveyResult> findByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(Integer studentId);

    Optional<SurveyResult> findFirstByStudent_StudentIdAndDeletedAtIsNullOrderByCreatedAtDesc(Integer studentId);

    List<SurveyResult> findBySurvey_SurveyIdAndDeletedAtIsNullOrderByCreatedAtDesc(Integer surveyId);

    @Query("SELECT r FROM SurveyResult r JOIN FETCH r.student JOIN FETCH r.survey WHERE r.deletedAt IS NULL ORDER BY r.createdAt DESC")
    List<SurveyResult> findAllActiveWithStudentAndSurveyOrderByCreatedAtDesc();

    @Query("""
            SELECT r FROM SurveyResult r
            JOIN FETCH r.student
            JOIN FETCH r.survey
            WHERE r.student.studentId IN :studentIds AND r.deletedAt IS NULL
            ORDER BY r.createdAt DESC
            """)
    List<SurveyResult> findAllActiveByStudentIdsWithSurveyOrderByCreatedAtDesc(
            @Param("studentIds") Collection<Integer> studentIds
    );

    @Query("""
            SELECT COUNT(r) FROM SurveyResult r
            WHERE r.deletedAt IS NULL
              AND r.status = :status
              AND r.createdAt >= :start
              AND r.createdAt < :end
            """)
    long countByStatusInPeriod(@Param("status") SurveyResultStatus status,
                               @Param("start") LocalDateTime start,
                               @Param("end") LocalDateTime end);
}
