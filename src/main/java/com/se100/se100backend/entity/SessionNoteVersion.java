package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.*;
import lombok.experimental.FieldDefaults;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.Immutable;

import java.time.LocalDateTime;

/**
 * Phiên bản ghi chú phiên tham vấn. Mỗi lần sửa tạo một dòng mới, không ghi đè.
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
        name = "\"Session_Note_Versions\"",
        uniqueConstraints = @UniqueConstraint(name = "uk_session_note_version", columnNames = {"\"SessionID\"", "\"Version\""})
)
public class SessionNoteVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"VersionID\"")
    Integer versionId;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"SessionID\"", nullable = false)
    CounselingSession session;

    @NotNull
    @Positive
    @Column(name = "\"Version\"", nullable = false)
    Integer version;

    /** Nội dung cần thiết - chỉ chuyên viên; admin và sinh viên không đọc (BR-11, FR-24) */
    @Column(name = "\"Content\"", columnDefinition = "text")
    String content;

    /** Nhận định chuyên môn - chỉ chuyên viên */
    @Column(name = "\"Assessment\"", columnDefinition = "text")
    String assessment;

    /** Phần duy nhất sinh viên được xem (US18) */
    @Column(name = "\"SharedInstructions\"", columnDefinition = "text")
    String sharedInstructions;

    @Column(name = "\"NextAppointmentDate\"")
    LocalDateTime nextAppointmentDate;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"EditedBy\"", nullable = false)
    Counselor editedBy;

    @CreationTimestamp
    @Column(name = "\"EditedAt\"", nullable = false, updatable = false)
    LocalDateTime editedAt;
}
