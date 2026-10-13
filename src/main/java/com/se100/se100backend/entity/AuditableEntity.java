package com.se100.se100backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.LastModifiedDate;

import java.time.LocalDateTime;

/**
 * Bảng có CreatedAt + UpdatedAt nhưng không xóa mềm.
 */
@Getter
@Setter
@MappedSuperclass
public abstract class AuditableEntity extends CreatedEntity {

    @LastModifiedDate
    @Column(name = "\"UpdatedAt\"")
    private LocalDateTime updatedAt;
}
