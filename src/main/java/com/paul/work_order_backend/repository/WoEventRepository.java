package com.paul.work_order_backend.repository;

import com.paul.work_order_backend.entity.WoAction;
import com.paul.work_order_backend.entity.WoEvent;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WoEventRepository extends JpaRepository<WoEvent, Long> {

    @Query("SELECT e FROM WoEvent e WHERE e.ticketId = :ticketId ORDER BY e.woVersion ASC")
    List<WoEvent> listByTicketOrderByWoVersion(@Param("ticketId") Long ticketId);

    @Query("""
            SELECT e FROM WoEvent e
            WHERE e.ticketId = :ticketId
              AND e.action = :action
              AND e.assignmentNo = :assignmentNo
            ORDER BY e.woVersion DESC
            """)
    List<WoEvent> findByTicketAndActionAndAssignmentNo(
            @Param("ticketId") Long ticketId,
            @Param("action") WoAction action,
            @Param("assignmentNo") long assignmentNo
    );

    @Query("""
            SELECT e FROM WoEvent e
            WHERE e.ticketId IN :ticketIds
              AND e.action = 'REASSIGNED'
            ORDER BY e.ticketId ASC, e.assignmentNo ASC
            """)
    List<WoEvent> findReassignmentsByTicketIds(@Param("ticketIds") Collection<Long> ticketIds);

    @Query("SELECT e FROM WoEvent e WHERE e.ticketId IN :ticketIds ORDER BY e.ticketId ASC, e.woVersion ASC")
    List<WoEvent> findByTicketIdInOrderByWoVersion(@Param("ticketIds") Collection<Long> ticketIds);

    default Optional<WoEvent> findReassignmentForTurn(Long ticketId, long assignmentNo) {
        List<WoEvent> list = findByTicketAndActionAndAssignmentNo(ticketId, WoAction.REASSIGNED, assignmentNo);
        return list.isEmpty() ? Optional.empty() : Optional.of(list.getFirst());
    }
}
