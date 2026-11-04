package com.se100.se100backend.repository.specification;

import com.se100.se100backend.entity.Counselor;
import com.se100.se100backend.entity.EmergencyContact;
import com.se100.se100backend.entity.Student;
import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.jpa.domain.Specification;

/**
 * Điều kiện lọc danh sách tài khoản cho trang quản trị.
 * Users không có quan hệ ngược tới Students/Counselors nên tìm theo họ tên bằng subquery.
 */
public final class UserSpecifications {

    private static final char LIKE_ESCAPE = '\\';

    private UserSpecifications() {
    }

    public static Specification<User> hasRole(UserRole role) {
        return (root, query, cb) -> cb.equal(root.get("role"), role);
    }

    public static Specification<User> hasStatus(UserStatus status) {
        return (root, query, cb) -> cb.equal(root.get("status"), status);
    }

    public static Specification<User> notDeleted() {
        return (root, query, cb) -> cb.isNull(root.get("deletedAt"));
    }

    /** Khớp username, họ tên / MSSV / email sinh viên, họ tên chuyên viên hoặc họ tên người liên hệ */
    public static Specification<User> matchesKeyword(String keyword) {
        String pattern = "%" + escapeLike(keyword.trim().toLowerCase()) + "%";
        return (root, query, cb) -> {
            Subquery<Integer> students = query.subquery(Integer.class);
            Root<Student> student = students.from(Student.class);
            students.select(student.get("studentId")).where(cb.or(
                    cb.like(cb.lower(student.get("fullName")), pattern, LIKE_ESCAPE),
                    cb.like(cb.lower(student.get("studentCode")), pattern, LIKE_ESCAPE),
                    cb.like(cb.lower(student.get("email")), pattern, LIKE_ESCAPE)));

            Subquery<Integer> counselors = query.subquery(Integer.class);
            Root<Counselor> counselor = counselors.from(Counselor.class);
            counselors.select(counselor.get("counselorId"))
                    .where(cb.like(cb.lower(counselor.get("fullName")), pattern, LIKE_ESCAPE));

            Subquery<Integer> contacts = query.subquery(Integer.class);
            Root<EmergencyContact> contact = contacts.from(EmergencyContact.class);
            contacts.select(contact.get("user").get("userId")).where(
                    cb.isNull(contact.get("deletedAt")),
                    cb.like(cb.lower(contact.get("fullName")), pattern, LIKE_ESCAPE));

            return cb.or(
                    cb.like(cb.lower(root.get("username")), pattern, LIKE_ESCAPE),
                    root.get("userId").in(students),
                    root.get("userId").in(counselors),
                    root.get("userId").in(contacts));
        };
    }

    /** Ký tự % và _ người dùng nhập được hiểu là chữ thường, không phải wildcard */
    static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
