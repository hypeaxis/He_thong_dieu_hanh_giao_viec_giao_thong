package com.paul.work_order_backend.repository;

import com.paul.work_order_backend.entity.UserDevice;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface UserDeviceRepository extends JpaRepository<UserDevice, Long> {

    Optional<UserDevice> findByDeviceId(String deviceId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT d FROM UserDevice d WHERE d.id = :id")
    Optional<UserDevice> lockById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT d FROM UserDevice d WHERE d.id IN :ids ORDER BY d.id ASC")
    List<UserDevice> lockAllByIdOrderByIdAsc(@Param("ids") List<Long> ids);

    @Query("SELECT d.id FROM UserDevice d WHERE d.deviceId = :deviceId OR (:pushToken IS NOT NULL AND d.pushToken = :pushToken) ORDER BY d.id ASC")
    List<Long> findConflictingIds(@Param("deviceId") String deviceId, @Param("pushToken") String pushToken);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT d FROM UserDevice d WHERE d.userId = :userId AND d.deviceId = :deviceId AND d.bindingId = :bindingId")
    Optional<UserDevice> findBindingForUpdate(
            @Param("userId") Long userId,
            @Param("deviceId") String deviceId,
            @Param("bindingId") String bindingId
    );

    @Query("SELECT d FROM UserDevice d WHERE d.userId = :userId ORDER BY d.id ASC")
    Page<UserDevice> findByUserIdOrderByIdAsc(@Param("userId") Long userId, Pageable pageable);

    @Query("SELECT d FROM UserDevice d WHERE d.userId = :userId AND d.active = true AND d.pushToken IS NOT NULL ORDER BY d.id ASC")
    List<UserDevice> listActiveTargets(@Param("userId") Long userId);
}
