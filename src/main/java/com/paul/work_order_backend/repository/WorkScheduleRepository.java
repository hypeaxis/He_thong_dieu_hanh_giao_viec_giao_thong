package com.paul.work_order_backend.repository;

import com.paul.work_order_backend.entity.WorkSchedule;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface WorkScheduleRepository extends JpaRepository<WorkSchedule, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT s FROM WorkSchedule s WHERE s.id = :id")
    Optional<WorkSchedule> lockById(@Param("id") Long id);

    @Query("SELECT s FROM WorkSchedule s ORDER BY s.id ASC")
    Page<WorkSchedule> findAllOrderByIdAsc(Pageable pageable);

    @Query("SELECT s.id FROM WorkSchedule s WHERE s.active = true AND s.nextRunAt <= :now ORDER BY s.nextRunAt ASC, s.id ASC")
    List<Long> findDueIds(@Param("now") OffsetDateTime now, Pageable pageable);

    boolean existsByTitle(String title);
}
