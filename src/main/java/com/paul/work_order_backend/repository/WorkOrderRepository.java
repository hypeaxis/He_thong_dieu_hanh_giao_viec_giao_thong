package com.paul.work_order_backend.repository;

import com.paul.work_order_backend.entity.WorkOrder;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

public interface WorkOrderRepository extends JpaRepository<WorkOrder, Long> {

    @Query(value = "SELECT seq_work_orders.NEXTVAL FROM dual", nativeQuery = true)
    long nextId();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT w FROM WorkOrder w WHERE w.id = :id")
    Optional<WorkOrder> lockById(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "5000"))
    @Query("SELECT w FROM WorkOrder w WHERE w.sourceSystem = :sourceSystem AND w.externalTicketId = :externalTicketId")
    Optional<WorkOrder> lockBySourceKey(
            @Param("sourceSystem") String sourceSystem,
            @Param("externalTicketId") String externalTicketId
    );

    Optional<WorkOrder> findByCreationKey(String creationKey);

    @Query("SELECT w.version FROM WorkOrder w WHERE w.id = :id")
    Optional<Long> findCurrentVersionById(@Param("id") Long id);
}
