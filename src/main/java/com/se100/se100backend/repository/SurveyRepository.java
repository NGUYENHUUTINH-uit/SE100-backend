package com.se100.se100backend.repository;

import com.se100.se100backend.entity.Survey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SurveyRepository extends JpaRepository<Survey, Integer> {

    Optional<Survey> findByTitleAndVersionAndDeletedAtIsNull(String title, String version);

    Optional<Survey> findByTitleAndVersionAndDeletedAtIsNullAndSurveyIdNot(String title, String version, Integer surveyId);

    Optional<Survey> findBySurveyIdAndDeletedAtIsNull(Integer surveyId);

    List<Survey> findByDeletedAtIsNullOrderByCreatedAtDesc();

    List<Survey> findByIsApprovedTrueAndIsActiveVersionTrueAndDeletedAtIsNull();

    Optional<Survey> findFirstByIsApprovedTrueAndIsActiveVersionTrueAndDeletedAtIsNullOrderByCreatedAtDesc();

    @Modifying
    @Query("UPDATE Survey s SET s.isActiveVersion = false WHERE s.surveyId != :activeId AND s.isActiveVersion = true AND s.deletedAt IS NULL")
    void deactivateAllOtherActiveSurveys(@Param("activeId") Integer activeId);
}
