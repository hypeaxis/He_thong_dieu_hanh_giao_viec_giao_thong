package com.paul.work_order_backend.repository;

import com.paul.work_order_backend.entity.AppUser;
import com.paul.work_order_backend.entity.UserRole;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsername(String username);

    boolean existsByUsername(String username);

    @Query("SELECT u FROM AppUser u WHERE u.id = :id AND u.active = true")
    Optional<AppUser> findActiveById(@Param("id") Long id);

    @Query("SELECT u FROM AppUser u WHERE u.id = :id AND u.role = 'FT' AND u.active = true")
    Optional<AppUser> findActiveFtById(@Param("id") Long id);

    @Query("SELECT u FROM AppUser u WHERE u.id = :id AND u.role = 'FT'")
    Optional<AppUser> findFtIncludingInactive(@Param("id") Long id);

    @Query("""
            SELECT u FROM AppUser u
            WHERE (:role IS NULL OR u.role = :role)
              AND (:active IS NULL OR u.active = :active)
              AND u.role IN :allowedRoles
            ORDER BY u.id ASC
            """)
    Page<AppUser> searchUsers(
            @Param("role") UserRole role,
            @Param("active") Boolean active,
            @Param("allowedRoles") Collection<UserRole> allowedRoles,
            Pageable pageable
    );

    List<AppUser> findByIdIn(Collection<Long> ids);
}
