package com.se100.se100backend.entity;

import com.se100.se100backend.enums.ReportFormat;
import com.se100.se100backend.enums.ReportType;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDate;

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Report_Exports\"",
        check = @CheckConstraint(name = "chk_report_exports_period", constraint = "\"PeriodTo\" >= \"PeriodFrom\"")
)
public class ReportExport extends CreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ExportID\"")
    Integer exportId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"UserID\"", nullable = false)
    User user;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"ReportType\"", nullable = false)
    ReportType reportType;

    @NotNull
    @Column(name = "\"PeriodFrom\"", nullable = false)
    LocalDate periodFrom;

    @NotNull
    @Column(name = "\"PeriodTo\"", nullable = false)
    LocalDate periodTo;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"Format\"")
    ReportFormat format;
}
