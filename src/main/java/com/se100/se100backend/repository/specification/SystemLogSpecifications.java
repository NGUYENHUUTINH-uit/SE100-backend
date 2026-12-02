package com.se100.se100backend.repository.specification;

import com.se100.se100backend.entity.SystemLog;
import com.se100.se100backend.enums.LogResult;
import jakarta.persistence.criteria.JoinType;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDateTime;

/** Điều kiện lọc nhật ký thao tác (FR-50) */
public final class SystemLogSpecifications {

    private SystemLogSpecifications() {
    }

    /** Khớp một phần username; LEFT JOIN vì dòng do hệ thống ghi không có người dùng */
    public static Specification<SystemLog> usernameContains(String username) {
        String pattern = "%" + UserSpecifications.escapeLike(username.trim().toLowerCase()) + "%";
        return (root, query, cb) -> cb.like(cb.lower(root.join("user", JoinType.LEFT).get("username")), pattern, '\\');
    }

    /** Chỉ các dòng do hệ thống tự ghi (job leo thang, hết hạn lịch…) */
    public static Specification<SystemLog> bySystem() {
        return (root, query, cb) -> cb.isNull(root.get("user"));
    }

    public static Specification<SystemLog> hasAction(String action) {
        return (root, query, cb) -> cb.equal(root.get("action"), action);
    }

    public static Specification<SystemLog> hasResult(LogResult result) {
        return (root, query, cb) -> cb.equal(root.get("result"), result);
    }

    public static Specification<SystemLog> createdFrom(LocalDateTime from) {
        return (root, query, cb) -> cb.greaterThanOrEqualTo(root.get("createdAt"), from);
    }

    public static Specification<SystemLog> createdBefore(LocalDateTime to) {
        return (root, query, cb) -> cb.lessThan(root.get("createdAt"), to);
    }
}
