package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

/**
 * Bàn giao yêu cầu giữa các chuyên viên (không xóa).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Immutable
@Table(name = "\"Request_Handovers\"")
public class RequestHandover {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"HandoverID\"")
    Integer handoverId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"RequestID\"", nullable = false)
    SupportRequest request;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"FromCounselorID\"", nullable = false)
    Counselor fromCounselor;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"ToCounselorID\"", nullable = false)
    Counselor toCounselor;

    @Column(name = "\"Note\"", columnDefinition = "text")
    String note;

    @CreationTimestamp
    @Column(name = "\"HandoverAt\"", nullable = false, updatable = false)
    LocalDateTime handoverAt;
}
