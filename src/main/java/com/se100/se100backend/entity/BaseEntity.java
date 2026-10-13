package com.se100.se100backend.entity;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Bảng có CreatedAt + UpdatedAt + DeletedAt (xóa mềm - quyết định số 3).
 * DeletedAt chỉ dùng cho lưu trữ hệ thống, không có nút xóa trên giao diện (BR-10/NFR-09).
 */
@Getter
@Setter
@MappedSuperclass
public abstract class BaseEntity extends AuditableEntity {

    @Column(name = "\"DeletedAt\"")
    private LocalDateTime deletedAt;

    public boolean isDeleted() {
        return deletedAt != null;
    }
}
