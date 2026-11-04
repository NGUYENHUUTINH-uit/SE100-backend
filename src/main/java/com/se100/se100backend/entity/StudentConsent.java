package com.se100.se100backend.entity;

import com.se100.se100backend.enums.ConsentAction;
import com.se100.se100backend.enums.ConsentScope;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

/**
 * Chấp thuận của sinh viên theo từng phạm vi - chỉ thêm dòng mới, không sửa (FR-03, US02).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Immutable
@Table(
        name = "\"Student_Consents\"",
        indexes = @Index(name = "idx_student_consents_scope_time", columnList = "\"StudentID\", \"ScopeType\", \"ConsentedAt\"")
)
public class StudentConsent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ConsentID\"")
    Integer consentId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"StudentID\"", nullable = false)
    Student student;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"ScopeType\"", nullable = false)
    ConsentScope scopeType;

    @Builder.Default
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Action\"", nullable = false)
    ConsentAction action = ConsentAction.GRANTED;

    @Size(max = 50)
    @Column(name = "\"PolicyVersion\"", length = 50)
    String policyVersion;

    @CreationTimestamp
    @Column(name = "\"ConsentedAt\"", nullable = false, updatable = false)
    LocalDateTime consentedAt;
}
