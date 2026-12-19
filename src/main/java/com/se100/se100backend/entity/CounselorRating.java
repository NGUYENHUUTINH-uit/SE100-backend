package com.se100.se100backend.entity;

import com.se100.se100backend.enums.RatingTargetType;
import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(name = "\"Counselor_Ratings\"")
public class CounselorRating extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"RatingID\"")
    Integer ratingId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"StudentID\"", nullable = false)
    Student student;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CounselorID\"", nullable = false)
    Counselor counselor;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"TargetType\"", nullable = false, length = 30)
    RatingTargetType targetType;

    @NotNull
    @Column(name = "\"TargetID\"", nullable = false)
    Integer targetId;

    @NotNull
    @Min(1)
    @Max(5)
    @Column(name = "\"Stars\"", nullable = false)
    Integer stars;

    @Column(name = "\"Comment\"", columnDefinition = "TEXT")
    String comment;
}
