package com.se100.se100backend.entity;

import com.se100.se100backend.enums.ConsentAction;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.Immutable;

/**
 * Lịch sử cấp/thu hồi quyền chia sẻ với từng người liên hệ (FR-08, US07).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Immutable
@Table(name = "\"Consent_History\"")
public class ConsentHistory extends CreatedEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ConsentID\"")
    Integer consentId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ContactID\"", nullable = false)
    EmergencyContact contact;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"StudentID\"", nullable = false)
    Student student;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Action\"", nullable = false)
    ConsentAction action;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ActionBy\"", nullable = false)
    User actionBy;
}
