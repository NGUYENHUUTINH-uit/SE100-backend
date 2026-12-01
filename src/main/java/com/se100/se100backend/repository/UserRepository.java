package com.se100.se100backend.repository;

import com.se100.se100backend.entity.User;
import com.se100.se100backend.enums.UserRole;
import com.se100.se100backend.enums.UserStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Integer>, JpaSpecificationExecutor<User> {

    Optional<User> findByUsername(String username);

    Optional<User> findByUsernameAndDeletedAtIsNull(String username);

    boolean existsByUsername(String username);

    /**
     * Khóa các quản trị viên đang hoạt động: hai admin khóa lẫn nhau cùng lúc
     * không thể cùng vượt qua kiểm tra "còn ít nhất một admin".
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT u FROM User u WHERE u.role = :role AND u.status = :status AND u.deletedAt IS NULL")
    List<User> lockByRoleAndStatus(@Param("role") UserRole role, @Param("status") UserStatus status);

    @Query("SELECT u FROM User u WHERE u.role = :role AND u.status = :status AND u.deletedAt IS NULL")
    List<User> findActiveByRoleAndStatus(@Param("role") UserRole role, @Param("status") UserStatus status);

    @Query("""
            SELECT u.role AS role, u.status AS status, COUNT(u) AS total
            FROM User u WHERE u.deletedAt IS NULL
            GROUP BY u.role, u.status
            """)
    List<RoleStatusCount> countGroupByRoleAndStatus();

    interface RoleStatusCount {
        UserRole getRole();

        UserStatus getStatus();

        long getTotal();
    }
}
