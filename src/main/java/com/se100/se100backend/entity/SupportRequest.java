package com.se100.se100backend.entity;

import com.se100.se100backend.enums.IssueGroup;
import com.se100.se100backend.enums.RequestSource;
import com.se100.se100backend.enums.RequestStatus;
import com.se100.se100backend.enums.SeverityLevel;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Yêu cầu hỗ trợ / sự kiện SOS.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Support_Requests\"",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_support_requests_idempotency", // Bấm SOS 5 lần chỉ tạo 1 sự kiện
                columnNames = {"\"StudentID\"", "\"IdempotencyKey\""}
        ),
        indexes = {
                // Job leo thang 3 phút / 8 phút quét theo cặp cột này
                @Index(name = "idx_support_requests_status_created", columnList = "\"Status\", \"CreatedAt\""),
                @Index(name = "idx_support_requests_assigned_status", columnList = "\"AssignedTo\", \"Status\"")
        }
)
public class SupportRequest extends BaseEntity {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"RequestID\"")
    Integer requestId;

    /** Mã theo dõi (FR-10, FR-11) */
    @NotBlank
    @Size(max = 50)
    @Column(name = "\"RequestCode\"", unique = true, nullable = false, length = 50, updatable = false)
    String requestCode;

    /** Chống gửi lặp SOS (FR-30, NFR-07) */
    @Size(max = 100)
    @Column(name = "\"IdempotencyKey\"", length = 100, updatable = false)
    String idempotencyKey;

    /** Nullable: SOS có thể đến trước khi có hồ sơ */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ProfileID\"")
    SupportProfile profile;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"StudentID\"", nullable = false)
    Student student;

    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Source\"", nullable = false)
    RequestSource source;

    @NotNull
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "\"CreatedBy\"", nullable = false, updatable = false)
    User createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"AssignedTo\"")
    Counselor assignedTo;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ShiftID\"")
    DutyShift shift;

    @Enumerated(EnumType.STRING)
    @Column(name = "\"IssueGroup\"")
    IssueGroup issueGroup;

    @Column(name = "\"Description\"", columnDefinition = "text")
    String description;

    /** Số sinh viên cung cấp trong yêu cầu (US21) */
    @Pattern(regexp = "^\\+?[0-9]{9,15}$", message = "Số điện thoại không hợp lệ")
    @Column(name = "\"ContactPhone\"", length = 20)
    String contactPhone;

    /** Tọa độ GPS khi kích hoạt SOS (SE1-69) */
    @Column(name = "\"Latitude\"")
    Double latitude;

    @Column(name = "\"Longitude\"")
    Double longitude;

    /** Thời điểm client kích hoạt SOS (SE1-69) */
    @Column(name = "\"TriggeredAt\"")
    LocalDateTime triggeredAt;

    /** US33, FR-41 */
    @Builder.Default
    @Column(name = "\"IsOutOfHours\"", nullable = false)
    Boolean isOutOfHours = false;

    // ---------- Mức độ nghiêm trọng ----------

    @Enumerated(EnumType.STRING)
    @Column(name = "\"SeverityLevel\"")
    SeverityLevel severityLevel;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"SeverityDecidedBy\"")
    Counselor severityDecidedBy;

    @Column(name = "\"SeverityDecidedAt\"")
    LocalDateTime severityDecidedAt;

    // ---------- Trạng thái & leo thang ----------

    @Builder.Default
    @NotNull
    @Enumerated(EnumType.STRING)
    @Column(name = "\"Status\"", nullable = false)
    RequestStatus status = RequestStatus.PENDING;

    /** Thời điểm bấm "Đã tiếp nhận" (US31) */
    @Column(name = "\"AcknowledgedAt\"")
    LocalDateTime acknowledgedAt;

    @Column(name = "\"BackupNotifiedAt\"")
    LocalDateTime backupNotifiedAt;

    @Column(name = "\"EscalatedToSupervisorAt\"")
    LocalDateTime escalatedToSupervisorAt;

    @Column(name = "\"VerifyResult\"", columnDefinition = "text")
    String verifyResult;

    // ---------- SOS giả ----------

    @Builder.Default
    @Column(name = "\"IsFalseSOS\"", nullable = false)
    Boolean isFalseSos = false;

    @Column(name = "\"FalseSOSReason\"", columnDefinition = "text")
    String falseSosReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"FalseSOSMarkedBy\"")
    Counselor falseSosMarkedBy;

    @Column(name = "\"FalseSOSMarkedAt\"")
    LocalDateTime falseSosMarkedAt;

    // ---------- Đóng sự kiện ----------

    /** Bắt buộc trước khi đóng (FR-39) */
    @Column(name = "\"ResolutionNote\"", columnDefinition = "text")
    String resolutionNote;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"ClosedBy\"")
    Counselor closedBy;

    @Column(name = "\"ClosedAt\"")
    LocalDateTime closedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "\"DeletedBy\"")
    User deletedBy;

    // ---------- Quan hệ ngược (One-to-Many) ----------

    @Builder.Default
    @OneToMany(mappedBy = "request")
    @OrderBy("createdAt ASC")
    List<RequestUpdate> updates = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "request")
    @OrderBy("performedAt ASC")
    List<RequestAction> actions = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "request")
    @OrderBy("handoverAt ASC")
    List<RequestHandover> handovers = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "request")
    @OrderBy("calledAt ASC")
    List<CallLog> callLogs = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "request")
    List<EmergencyAlert> alerts = new ArrayList<>();

    @Builder.Default
    @OneToMany(mappedBy = "request")
    List<Notification> notifications = new ArrayList<>();

    /** FR-39: chỉ được đóng khi đã có ghi chú kết quả */
    public boolean canClose() {
        return resolutionNote != null && !resolutionNote.isBlank();
    }
}
