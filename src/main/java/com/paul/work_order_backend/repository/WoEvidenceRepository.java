package com.paul.work_order_backend.repository;

import com.paul.work_order_backend.entity.WoEvidence;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WoEvidenceRepository extends JpaRepository<WoEvidence, Long> {

    boolean existsByTicketIdAndAssignmentNo(Long ticketId, long assignmentNo);

    Optional<WoEvidence> findByTicketIdAndAssignmentNo(Long ticketId, long assignmentNo);

    @Query("SELECT e FROM WoEvidence e WHERE e.ticketId = :ticketId ORDER BY e.assignmentNo DESC")
    List<WoEvidence> listByTicketOrderByAssignmentNoDesc(@Param("ticketId") Long ticketId);

    @Query("SELECT e FROM WoEvidence e WHERE e.ticketId = :ticketId AND e.submittedBy = :submittedBy ORDER BY e.assignmentNo DESC")
    List<WoEvidence> listByTicketAndSubmittedByOrderByAssignmentNoDesc(
            @Param("ticketId") Long ticketId,
            @Param("submittedBy") Long submittedBy
    );
}
