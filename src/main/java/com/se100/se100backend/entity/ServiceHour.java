package com.se100.se100backend.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import lombok.experimental.FieldDefaults;

import java.time.LocalTime;

/**
 * Khung giờ phục vụ trong tuần.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@FieldDefaults(level = AccessLevel.PRIVATE)
@Entity
@Table(
        name = "\"Service_Hours\"",
        check = {
                @CheckConstraint(name = "chk_service_hours_day", constraint = "\"DayOfWeek\" BETWEEN 1 AND 7"),
                @CheckConstraint(name = "chk_service_hours_time", constraint = "\"CloseTime\" > \"OpenTime\"")
        }
)
public class ServiceHour {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "\"ServiceHourID\"")
    Integer serviceHourId;

    /** 1 = Thứ hai ... 7 = Chủ nhật */
    @NotNull
    @Min(1)
    @Max(7)
    @Column(name = "\"DayOfWeek\"", nullable = false)
    Integer dayOfWeek;

    @NotNull
    @Column(name = "\"OpenTime\"", nullable = false)
    LocalTime openTime;

    @NotNull
    @Column(name = "\"CloseTime\"", nullable = false)
    LocalTime closeTime;
}
