package com.se100.se100backend.entity;

import com.se100.se100backend.enums.SurveyResultStatus;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import org.hibernate.annotations.ColumnTransformer;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Survey_Results\"")
public class SurveyResult extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ResultID\"")
    Integer resultId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"StudentID\"", nullable = false)
    Student student;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"SurveyID\"", nullable = false)
    Survey survey;

    /** NULL khi chưa đủ dữ liệu (FR-13) */
    @Column(name = "\"Score\"")
    Double score;

    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "\"ResponsesJSON\"", columnDefinition = "jsonb")
    String responsesJson;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Status\"", nullable = false)
    SurveyResultStatus status;
}
