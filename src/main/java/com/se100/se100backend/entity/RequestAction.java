package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

/**
 * Nhật ký hành động của chuyên viên trên yêu cầu (không xóa).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Immutable
@Table(name = "\"Request_Actions\"")
public class RequestAction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ActionID\"")
    Integer actionId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"RequestID\"", nullable = false)
    SupportRequest request;

    @NotBlank
    @Size(max = 50)
    @Column(name = "\"ActionType\"", nullable = false, length = 50)
    String actionType;

    @Column(name = "\"Note\"", columnDefinition = "text")
    String note;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"PerformedBy\"", nullable = false)
    Counselor performedBy;

    @CreationTimestamp
    @Column(name = "\"PerformedAt\"", nullable = false, updatable = false)
    LocalDateTime performedAt;
}
