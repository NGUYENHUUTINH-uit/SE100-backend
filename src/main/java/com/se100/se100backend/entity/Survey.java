package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.hibernate.annotations.ColumnTransformer;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Bộ khảo sát: Chuyên viên hoặc Quản trị viên nhập, chỉ Chuyên viên duyệt (quyết định số 4).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Surveys\"",
        uniqueConstraints = @UniqueConstraint(name = "uk_surveys_title_version", columnNames = {"\"Title\"", "\"Version\""})
)
public class Survey extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"SurveyID\"")
    Integer surveyId;

    @NotBlank
    @Size(max = 255)
    @Column(name = "\"Title\"", nullable = false)
    String title;

    /** Nguồn bộ khảo sát (FR-12) */
    @Size(max = 255)
    @Column(name = "\"Source\"")
    String source;

    @NotBlank
    @Size(max = 20)
    @Column(name = "\"Version\"", nullable = false, length = 20)
    String version;

    /** JSON: câu hỏi, phương án, câu bắt buộc */
    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "\"Questions\"", columnDefinition = "jsonb")
    String questions;

    /** JSON: quy tắc tính điểm */
    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "\"ScoringRules\"", columnDefinition = "jsonb")
    String scoringRules;

    /** Chuyên viên hoặc Quản trị viên (quyết định số 4) */
    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CreatedBy\"", nullable = false, updatable = false)
    User createdBy;

    @Builder.Default
    @Column(name = "\"IsApproved\"", nullable = false)
    Boolean isApproved = false;

    /** Chỉ chuyên viên được duyệt */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ApprovedBy\"")
    Counselor approvedBy;

    @Column(name = "\"ApprovedAt\"")
    LocalDateTime approvedAt;

    @Builder.Default
    @Column(name = "\"IsActiveVersion\"", nullable = false)
    Boolean isActiveVersion = false;

    @Builder.Default
    @OneToMany(mappedBy = "survey")
    List<SurveyResult> results = new ArrayList<>();
}
