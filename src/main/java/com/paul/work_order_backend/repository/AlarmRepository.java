package com.paul.work_order_backend.repository;

import com.paul.work_order_backend.entity.Alarm;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AlarmRepository extends JpaRepository<Alarm, Long> {

    Optional<Alarm> findByTicketIdAndExternalAlarmId(Long ticketId, String externalAlarmId);

    @Query("SELECT a FROM Alarm a WHERE a.ticketId = :ticketId ORDER BY a.receivedAt ASC, a.id ASC")
    List<Alarm> listByTicketOrderByReceivedAtAndId(@Param("ticketId") Long ticketId);
}
