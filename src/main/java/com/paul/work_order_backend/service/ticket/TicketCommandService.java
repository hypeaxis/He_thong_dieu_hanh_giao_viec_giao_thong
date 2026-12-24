package com.paul.work_order_backend.service.ticket;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.common.RequestValidation;
import com.paul.work_order_backend.common.TraceIdFilter;
import com.paul.work_order_backend.dto.evidence.CompleteRequest;
import com.paul.work_order_backend.service.evidence.EvidenceService;
import com.paul.work_order_backend.entity.WoEvidence;
import com.paul.work_order_backend.repository.WoEvidenceRepository;
import com.paul.work_order_backend.entity.UserRole;
import com.paul.work_order_backend.repository.AppUserRepository;
import com.paul.work_order_backend.integration.push.PushIntent;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.dto.ticket.ApproveRequest;
import com.paul.work_order_backend.dto.ticket.AssignRequest;
import com.paul.work_order_backend.dto.ticket.CreateTicketRequest;
import com.paul.work_order_backend.dto.ticket.ReasonRequest;
import com.paul.work_order_backend.dto.ticket.ReturnReceipt;
import com.paul.work_order_backend.dto.ticket.VersionRequest;
import com.paul.work_order_backend.dto.ticket.WoDto;
import com.paul.work_order_backend.entity.ActorType;
import com.paul.work_order_backend.entity.Priority;
import com.paul.work_order_backend.entity.WoEvent;
import com.paul.work_order_backend.entity.WoSource;
import com.paul.work_order_backend.entity.WorkOrder;
import com.paul.work_order_backend.repository.WoEventRepository;
import com.paul.work_order_backend.repository.WorkOrderRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class TicketCommandService {

    public record CreateResult(boolean created, WoDto wo) {
    }

    private static final Logger log = LoggerFactory.getLogger(TicketCommandService.class);

    private final WorkOrderRepository workOrderRepository;
    private final WoEventRepository eventRepository;
    private final WoEvidenceRepository evidenceRepository;
    private final AppUserRepository userRepository;
    private final TicketStateMachine stateMachine;
    private final TicketMapper ticketMapper;
    private final CreationKeyHasher keyHasher;
    private final EvidenceService evidenceService;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate requiresNewTx;
    private final Clock clock;

    public TicketCommandService(
            WorkOrderRepository workOrderRepository,
            WoEventRepository eventRepository,
            WoEvidenceRepository evidenceRepository,
            AppUserRepository userRepository,
            TicketStateMachine stateMachine,
            TicketMapper ticketMapper,
            CreationKeyHasher keyHasher,
            EvidenceService evidenceService,
            ApplicationEventPublisher eventPublisher,
            PlatformTransactionManager txManager,
            Clock clock
    ) {
        this.workOrderRepository = workOrderRepository;
        this.eventRepository = eventRepository;
        this.evidenceRepository = evidenceRepository;
        this.userRepository = userRepository;
        this.stateMachine = stateMachine;
        this.ticketMapper = ticketMapper;
        this.keyHasher = keyHasher;
        this.evidenceService = evidenceService;
        this.eventPublisher = eventPublisher;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    public CreateResult createManualTicket(
            ActorPrincipal actor,
            String idempotencyKeyHeader,
            CreateTicketRequest request,
            String traceId
    ) {
        String normKey = RequestValidation.normalizeIdempotencyKey(idempotencyKeyHeader);
        String creationKey = "T01:" + actor.userId() + ":" + normKey;

        String title = RequestValidation.trimToNull(request.title());
        if (title == null || title.length() > 200) {
            throw ApiException.validation("title", "Tiêu đề phải từ 1 đến 200 ký tự.");
        }
        String description = RequestValidation.trimToNull(request.description());
        if (description != null && description.length() > 2000) {
            throw ApiException.validation("description", "Mô tả tối đa 2000 ký tự.");
        }
        String targetObject = RequestValidation.trimToNull(request.targetObject());
        if (targetObject != null && targetObject.length() > 160) {
            throw ApiException.validation("targetObject", "Đối tượng tối đa 160 ký tự.");
        }
        OffsetDateTime dueAtUtc = request.dueAt().withOffsetSameInstant(ZoneOffset.UTC);
        String creationHash = keyHasher.hashManual(
                title, description, targetObject, request.priority(), dueAtUtc, request.ftUserId());

        // Fast-path replay check BEFORE checking dueAt against current time
        Optional<CreateResult> replay = checkReplay(creationKey, creationHash);
        if (replay.isPresent()) {
            return replay.get();
        }

        try {
            return requiresNewTx.execute(status -> {
                Optional<WorkOrder> existingInTx = workOrderRepository.findByCreationKey(creationKey);
                if (existingInTx.isPresent()) {
                    return handleExistingCreationKey(existingInTx.get(), creationHash);
                }
                OffsetDateTime now = nowUtc();
                if (!dueAtUtc.isAfter(now)) {
                    throw ApiException.validation("dueAt", "Hạn hoàn thành phải sau thời điểm hiện tại.");
                }
                if (request.ftUserId() != null && userRepository.findActiveFtById(request.ftUserId()).isEmpty()) {
                    throw ApiException.validation(ErrorCode.INVALID_FT, "ftUserId",
                            "FT được chọn không tồn tại hoặc đã ngừng hoạt động.");
                }

                long id = workOrderRepository.nextId();
                WorkOrder wo = new WorkOrder();
                wo.setId(id);
                wo.setWoCode(TicketMapper.formatWoCode(id));
                wo.setSource(WoSource.MANUAL);
                wo.setCreationKey(creationKey);
                wo.setCreationHash(creationHash);
                wo.setTitle(title);
                wo.setDescription(description);
                wo.setTargetObject(targetObject);
                wo.setPriority(request.priority());
                wo.setDueAt(dueAtUtc);
                wo.setApprovalMode("CD");

                TicketStateMachine.TransitionOutcome s01 = stateMachine.create(
                        wo, ActorType.CD, actor.userId(), null, now);

                TicketStateMachine.TransitionOutcome s02 = null;
                if (request.ftUserId() != null) {
                    s02 = stateMachine.assign(wo, ActorType.CD, actor.userId(), request.ftUserId(), null, now);
                }

                workOrderRepository.saveAndFlush(wo);
                eventRepository.saveAndFlush(s01.event());
                if (s02 != null) {
                    WoEvent savedS02 = eventRepository.saveAndFlush(s02.event());
                    publishPush(wo, savedS02, s02, traceId);
                }

                return new CreateResult(true, ticketMapper.toDto(wo));
            });
        } catch (DataIntegrityViolationException ex) {
            if (isConstraint(ex, "UK_WO_CREATE")) {
                return checkReplay(creationKey, creationHash)
                        .orElseThrow(() -> ex);
            }
            throw ex;
        }
    }

    /**
     * Shared internal creation path for SCHEDULED work orders (both L04 run-now and ScheduleTickService).
     * Must be called inside an active transaction.
     */
    public WorkOrder createScheduledTicketInTx(
            Long scheduleId,
            OffsetDateTime scheduledAtUtc,
            String creationKey,
            String creationHash,
            String title,
            Priority priority,
            Long configuredFtUserId,
            int durationMinutes,
            OffsetDateTime now,
            String traceId
    ) {
        OffsetDateTime dueAt = now.plusMinutes(durationMinutes);
        boolean ftActive = configuredFtUserId != null
                && userRepository.findActiveFtById(configuredFtUserId).isPresent();

        long id = workOrderRepository.nextId();
        WorkOrder wo = new WorkOrder();
        wo.setId(id);
        wo.setWoCode(TicketMapper.formatWoCode(id));
        wo.setSource(WoSource.SCHEDULED);
        wo.setScheduleId(scheduleId);
        wo.setScheduledAt(scheduledAtUtc);
        wo.setCreationKey(creationKey);
        wo.setCreationHash(creationHash);
        wo.setTitle(title);
        wo.setPriority(priority);
        wo.setDueAt(dueAt);
        wo.setApprovalMode("CD");

        String createReason = ftActive ? null : "SCHEDULE_FT_INACTIVE";
        TicketStateMachine.TransitionOutcome s01 = stateMachine.create(
                wo, ActorType.SYSTEM, null, createReason, now);

        TicketStateMachine.TransitionOutcome s02 = null;
        if (ftActive) {
            s02 = stateMachine.assign(wo, ActorType.SYSTEM, null, configuredFtUserId, null, now);
        }

        workOrderRepository.saveAndFlush(wo);
        eventRepository.saveAndFlush(s01.event());
        if (s02 != null) {
            WoEvent savedS02 = eventRepository.saveAndFlush(s02.event());
            publishPush(wo, savedS02, s02, traceId);
        }
        return wo;
    }

    @Transactional
    public WoDto assign(Long ticketId, ActorPrincipal actor, AssignRequest request, String traceId) {
        RequestValidation.validatePositiveId(ticketId);
        WorkOrder wo = lockTicketOrThrow(ticketId);
        checkExpectedVersion(wo, request.expectedVersion());
        stateMachine.requireAssignable(wo);
        requireActiveFt(request.ftUserId());

        OffsetDateTime dueAtUtc = request.dueAt() != null
                ? request.dueAt().withOffsetSameInstant(ZoneOffset.UTC)
                : null;
        TicketStateMachine.TransitionOutcome outcome = stateMachine.assign(
                wo, ActorType.CD, actor.userId(), request.ftUserId(), dueAtUtc, nowUtc());

        workOrderRepository.saveAndFlush(wo);
        WoEvent savedEvent = eventRepository.saveAndFlush(outcome.event());
        publishPush(wo, savedEvent, outcome, traceId);
        return ticketMapper.toDto(wo);
    }

    @Transactional
    public Object reject(Long ticketId, ActorPrincipal actor, ReasonRequest request) {
        RequestValidation.validatePositiveId(ticketId);
        if (actor.role() == UserRole.FT) {
            WorkOrder wo = lockTicketForFt(ticketId, actor.userId());
            checkExpectedVersion(wo, request.expectedVersion());
            TicketStateMachine.TransitionOutcome outcome = stateMachine.ftReject(
                    wo, actor.userId(), request.reason(), nowUtc());
            workOrderRepository.saveAndFlush(wo);
            eventRepository.saveAndFlush(outcome.event());
            return new ReturnReceipt(wo.getId(), wo.getVersion(), wo.getStatus());
        }
        if (actor.role() == UserRole.CD) {
            WorkOrder wo = lockTicketOrThrow(ticketId);
            checkExpectedVersion(wo, request.expectedVersion());
            TicketStateMachine.TransitionOutcome outcome = stateMachine.cdReject(
                    wo, actor.userId(), request.reason(), nowUtc());
            workOrderRepository.saveAndFlush(wo);
            eventRepository.saveAndFlush(outcome.event());
            return ticketMapper.toDto(wo);
        }
        throw ApiException.forbidden("Chỉ CD hoặc FT được gọi thao tác từ chối.");
    }

    @Transactional
    public WoDto accept(Long ticketId, ActorPrincipal actor, VersionRequest request) {
        RequestValidation.validatePositiveId(ticketId);
        WorkOrder wo = lockTicketForFt(ticketId, actor.userId());
        checkExpectedVersion(wo, request.expectedVersion());

        TicketStateMachine.TransitionOutcome outcome = stateMachine.accept(wo, actor.userId(), nowUtc());
        workOrderRepository.saveAndFlush(wo);
        eventRepository.saveAndFlush(outcome.event());
        return ticketMapper.toDto(wo);
    }

    @Transactional
    public WoDto pause(Long ticketId, ActorPrincipal actor, ReasonRequest request) {
        RequestValidation.validatePositiveId(ticketId);
        WorkOrder wo = lockTicketForFt(ticketId, actor.userId());
        checkExpectedVersion(wo, request.expectedVersion());

        TicketStateMachine.TransitionOutcome outcome = stateMachine.pause(
                wo, actor.userId(), request.reason(), nowUtc());
        workOrderRepository.saveAndFlush(wo);
        eventRepository.saveAndFlush(outcome.event());
        return ticketMapper.toDto(wo);
    }

    @Transactional
    public WoDto resume(Long ticketId, ActorPrincipal actor, VersionRequest request) {
        RequestValidation.validatePositiveId(ticketId);
        WorkOrder wo = lockTicketForFt(ticketId, actor.userId());
        checkExpectedVersion(wo, request.expectedVersion());

        TicketStateMachine.TransitionOutcome outcome = stateMachine.resume(wo, actor.userId(), nowUtc());
        workOrderRepository.saveAndFlush(wo);
        eventRepository.saveAndFlush(outcome.event());
        return ticketMapper.toDto(wo);
    }

    public WoDto complete(Long ticketId, ActorPrincipal actor, CompleteRequest request) {
        // Reads Oracle only: owner, version and state come before the evidence checks and before any image I/O
        long assignmentNo = evidenceService.precheckForEvidence(ticketId, actor, request.expectedVersion()).getAssignmentNo();
        String description = RequestValidation.trimToNull(request.description());
        if (description != null && description.length() > 2000) {
            throw ApiException.validation("description", "Mô tả tối đa 2000 ký tự.");
        }
        List<String> imageKeys = request.imageKeys() == null ? List.of() : request.imageKeys();
        if (description == null && imageKeys.isEmpty()) {
            throw ApiException.validation(ErrorCode.EVIDENCE_REQUIRED, "description",
                    "Nhập mô tả hoặc gửi ít nhất một ảnh.");
        }

        // Only access Redis/MinIO when images are actually provided
        EvidenceService.PreparedImages prepared = evidenceService.prepareImagesForComplete(
                ticketId, assignmentNo, actor, request.expectedVersion(), imageKeys);

        AtomicBoolean commitAttempted = new AtomicBoolean();
        WoDto result;
        try {
            result = requiresNewTx.execute(status -> {
                WorkOrder wo = lockTicketForFt(ticketId, actor.userId());
                checkExpectedVersion(wo, request.expectedVersion());
                if (evidenceRepository.existsByTicketIdAndAssignmentNo(wo.getId(), wo.getAssignmentNo())) {
                    throw ApiException.invalidState("Lượt hiện tại đã nộp bằng chứng.");
                }

                OffsetDateTime now = nowUtc();
                TicketStateMachine.TransitionOutcome outcome = stateMachine.complete(wo, actor.userId(), now);

                WoEvidence evidence = new WoEvidence();
                evidence.setTicketId(wo.getId());
                evidence.setAssignmentNo(wo.getAssignmentNo());
                evidence.setSubmittedBy(actor.userId());
                evidence.setDescription(description);
                evidence.setImageKeys(evidenceService.serializeImageKeys(prepared.finalKeys()));
                evidence.setSubmittedAt(now);

                workOrderRepository.saveAndFlush(wo);
                evidenceRepository.saveAndFlush(evidence);
                eventRepository.saveAndFlush(outcome.event());
                WoDto dto = ticketMapper.toDto(wo);
                commitAttempted.set(true);
                return dto;
            });
        } catch (RuntimeException ex) {
            cleanupAfterFailedComplete(ticketId, assignmentNo, prepared.finalKeys(), ex, commitAttempted.get());
            throw ex;
        }
        evidenceService.cleanupAfterCommit(prepared);
        return result;
    }

    /**
     * Removes the final images of a failed T10 unless WO_EVIDENCES may refer to them: when the connection
     * breaks during commit, the error says nothing about whether Oracle kept the evidence.
     */
    private void cleanupAfterFailedComplete(
            Long ticketId,
            long assignmentNo,
            List<String> finalKeys,
            RuntimeException failure,
            boolean commitAttempted
    ) {
        if (finalKeys.isEmpty()) {
            return;
        }
        if (commitAttempted || !(failure instanceof ApiException)) {
            try {
                boolean saved = Boolean.TRUE.equals(requiresNewTx.execute(status -> {
                    if (commitAttempted) {
                        // Waits for a commit still running in Oracle; a lock timeout counts as "unknown"
                        workOrderRepository.lockById(ticketId);
                    }
                    return evidenceRepository.findByTicketIdAndAssignmentNo(ticketId, assignmentNo)
                            .filter(evidence -> evidenceService.refersToAny(evidence, finalKeys))
                            .isPresent();
                }));
                if (saved) {
                    log.warn("T10 failed after its evidence was committed, images kept [traceId={}] ticketId={}",
                            TraceIdFilter.currentTraceId(null), ticketId);
                    return;
                }
            } catch (RuntimeException checkFailure) {
                log.warn("T10 result unknown, {} final image(s) kept for manual check [traceId={}] ticketId={} assignmentNo={} cause={}",
                        finalKeys.size(), TraceIdFilter.currentTraceId(null), ticketId, assignmentNo,
                        checkFailure.getClass().getSimpleName());
                return;
            }
        }
        evidenceService.cleanupFinalKeys(finalKeys);
    }

    @Transactional
    public WoDto approve(Long ticketId, ActorPrincipal actor, ApproveRequest request, String traceId) {
        RequestValidation.validatePositiveId(ticketId);
        WorkOrder wo = lockTicketOrThrow(ticketId);
        checkExpectedVersion(wo, request.expectedVersion());
        stateMachine.requirePendingApproval(wo);

        String decision = request.decision() == null ? "" : request.decision().trim();
        if (!"ok".equals(decision) && !"not_ok".equals(decision)) {
            throw ApiException.validation("decision", "decision phải là ok hoặc not_ok.");
        }

        TicketStateMachine.TransitionOutcome outcome;
        if ("ok".equals(decision)) {
            outcome = stateMachine.approve(wo, actor.userId(), nowUtc());
        } else {
            requireActiveFt(request.ftUserId());
            outcome = stateMachine.reassign(wo, actor.userId(), request.ftUserId(), request.reason(), nowUtc());
        }

        workOrderRepository.saveAndFlush(wo);
        WoEvent savedEvent = eventRepository.saveAndFlush(outcome.event());
        publishPush(wo, savedEvent, outcome, traceId);
        return ticketMapper.toDto(wo);
    }

    public Optional<CreateResult> checkReplay(String creationKey, String creationHash) {
        return requiresNewTx.execute(status -> workOrderRepository.findByCreationKey(creationKey)
                .map(existing -> handleExistingCreationKey(existing, creationHash)));
    }

    public CreateResult handleExistingCreationKey(WorkOrder existing, String creationHash) {
        if (Objects.equals(existing.getCreationHash(), creationHash)) {
            return new CreateResult(false, ticketMapper.toDto(existing));
        }
        throw ApiException.conflict(ErrorCode.KEY_REUSED,
                "Idempotency-Key đã được sử dụng với nội dung khác.");
    }

    private WorkOrder lockTicketOrThrow(Long ticketId) {
        return workOrderRepository.lockById(ticketId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy WO."));
    }

    private WorkOrder lockTicketForFt(Long ticketId, Long ftUserId) {
        WorkOrder wo = lockTicketOrThrow(ticketId);
        if (!Objects.equals(wo.getFtUserId(), ftUserId)) {
            throw ApiException.notFound("Không tìm thấy WO.");
        }
        return wo;
    }

    private void requireActiveFt(Long ftUserId) {
        if (ftUserId == null || ftUserId < 1) {
            throw ApiException.validation("ftUserId", "Cần chọn FT đích, ftUserId là số nguyên dương.");
        }
        if (userRepository.findActiveFtById(ftUserId).isEmpty()) {
            throw ApiException.validation(ErrorCode.INVALID_FT, "ftUserId",
                    "FT được chọn không tồn tại hoặc đã ngừng hoạt động.");
        }
    }

    private void checkExpectedVersion(WorkOrder wo, long expectedVersion) {
        if (wo.getVersion() != expectedVersion) {
            throw ApiException.versionConflict("WO đã thay đổi. Hãy tải lại.", wo.getVersion());
        }
    }

    private void publishPush(
            WorkOrder wo,
            WoEvent savedEvent,
            TicketStateMachine.TransitionOutcome outcome,
            String traceId
    ) {
        if (outcome.pushType() != null && outcome.pushTargetFtId() != null) {
            eventPublisher.publishEvent(new PushIntent(
                    savedEvent.getId(),
                    wo.getId(),
                    wo.getWoCode(),
                    wo.getAssignmentNo(),
                    outcome.pushTargetFtId(),
                    outcome.pushType(),
                    wo.getPriority(),
                    wo.getTitle(),
                    traceId
            ));
        }
    }

    private OffsetDateTime nowUtc() {
        return OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
    }

    public static boolean isConstraint(Throwable ex, String constraintName) {
        Throwable cur = ex;
        while (cur != null) {
            String msg = cur.getMessage();
            if (msg != null && msg.toUpperCase().contains(constraintName.toUpperCase())) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }
}
