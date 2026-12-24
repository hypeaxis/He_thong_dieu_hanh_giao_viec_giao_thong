package com.paul.work_order_backend.service.schedule;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.common.PageDto;
import com.paul.work_order_backend.common.RequestValidation;
import com.paul.work_order_backend.entity.AppUser;
import com.paul.work_order_backend.repository.AppUserRepository;
import com.paul.work_order_backend.dto.schedule.NewScheduleRequest;
import com.paul.work_order_backend.dto.schedule.PatchScheduleRequest;
import com.paul.work_order_backend.dto.schedule.ScheduleDto;
import com.paul.work_order_backend.entity.WorkSchedule;
import com.paul.work_order_backend.repository.WorkScheduleRepository;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.service.ticket.CreationKeyHasher;
import com.paul.work_order_backend.service.ticket.TicketCommandService;
import com.paul.work_order_backend.service.ticket.TicketMapper;
import com.paul.work_order_backend.entity.WorkOrder;
import com.paul.work_order_backend.repository.WorkOrderRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class ScheduleService {

    private static final Logger log = LoggerFactory.getLogger(ScheduleService.class);

    private final WorkScheduleRepository scheduleRepository;
    private final AppUserRepository userRepository;
    private final WorkOrderRepository workOrderRepository;
    private final TicketCommandService ticketCommandService;
    private final TicketMapper ticketMapper;
    private final CreationKeyHasher keyHasher;
    private final ScheduleCalculator calculator;
    private final TransactionTemplate requiresNewTx;
    private final Clock clock;

    public ScheduleService(
            WorkScheduleRepository scheduleRepository,
            AppUserRepository userRepository,
            WorkOrderRepository workOrderRepository,
            TicketCommandService ticketCommandService,
            TicketMapper ticketMapper,
            CreationKeyHasher keyHasher,
            ScheduleCalculator calculator,
            PlatformTransactionManager txManager,
            Clock clock
    ) {
        this.scheduleRepository = scheduleRepository;
        this.userRepository = userRepository;
        this.workOrderRepository = workOrderRepository;
        this.ticketCommandService = ticketCommandService;
        this.ticketMapper = ticketMapper;
        this.keyHasher = keyHasher;
        this.calculator = calculator;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageDto<ScheduleDto> listSchedules(int page, int size) {
        RequestValidation.validatePageAndSize(page, size);
        Page<WorkSchedule> result = scheduleRepository.findAllOrderByIdAsc(RequestValidation.pageRequest(page, size));
        Set<Long> ftIds = result.getContent().stream().map(WorkSchedule::getFtUserId).collect(Collectors.toSet());
        Map<Long, String> names = new HashMap<>();
        if (!ftIds.isEmpty()) {
            for (AppUser u : userRepository.findByIdIn(ftIds)) {
                names.put(u.getId(), u.getFullName());
            }
        }
        List<ScheduleDto> items = result.getContent().stream()
                .map(s -> toDto(s, names.getOrDefault(s.getFtUserId(), "")))
                .toList();
        return new PageDto<>(items, page, size, result.getTotalElements());
    }

    @Transactional
    public ScheduleDto createSchedule(NewScheduleRequest request) {
        String title = RequestValidation.trimToNull(request.title());
        if (title == null || title.length() > 200) {
            throw ApiException.validation("title", "Tiêu đề phải từ 1 đến 200 ký tự.");
        }
        String cronExpr = RequestValidation.trimToNull(request.cronExpr());
        OffsetDateTime now = nowUtc();
        OffsetDateTime nextRun = calculator.computeNextRunAfter(cronExpr, now);

        AppUser ft = userRepository.findActiveFtById(request.ftUserId())
                .orElseThrow(() -> ApiException.validation(ErrorCode.INVALID_FT, "ftUserId",
                        "FT được chọn không tồn tại hoặc đã ngừng hoạt động."));

        WorkSchedule schedule = new WorkSchedule();
        schedule.setTitle(title);
        schedule.setPriority(request.priority());
        schedule.setFtUserId(ft.getId());
        schedule.setDurationMinutes(request.durationMinutes());
        schedule.setCronExpr(cronExpr);
        schedule.setActive(request.isActive());
        schedule.setNextRunAt(Boolean.TRUE.equals(request.isActive()) ? nextRun : null);
        schedule.setVersion(1L);

        WorkSchedule saved = scheduleRepository.saveAndFlush(schedule);
        return toDto(saved, ft.getFullName());
    }

    @Transactional
    public ScheduleDto patchSchedule(Long id, PatchScheduleRequest request) {
        RequestValidation.validatePositiveId(id);
        boolean hasAnyChange = request.title() != null
                || request.priority() != null
                || request.ftUserId() != null
                || request.durationMinutes() != null
                || request.cronExpr() != null
                || request.isActive() != null;

        WorkSchedule schedule = scheduleRepository.lockById(id)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy lịch định kỳ."));
        if (schedule.getVersion() != request.expectedVersion()) {
            throw ApiException.versionConflict("Lịch đã thay đổi. Hãy tải lại.", schedule.getVersion());
        }
        if (!request.explicitNulls().isEmpty()) {
            throw ApiException.validation(request.explicitNulls(), "Không nhận giá trị null. Bỏ trường nếu không đổi.");
        }
        if (!hasAnyChange) {
            throw ApiException.validation("title", "Cần truyền ít nhất một trường cần cập nhật.");
        }
        if (request.ftUserId() != null && request.ftUserId() < 1) {
            throw ApiException.validation("ftUserId", "ftUserId phải là số nguyên dương.");
        }
        if (request.durationMinutes() != null && (request.durationMinutes() < 1 || request.durationMinutes() > 525_600)) {
            throw ApiException.validation("durationMinutes", "durationMinutes phải từ 1 đến 525600.");
        }
        if (request.cronExpr() != null && (request.cronExpr().isEmpty() || request.cronExpr().length() > 120)) {
            throw ApiException.validation("cronExpr", "cronExpr từ 1 đến 120 ký tự.");
        }

        boolean isOnlyDeactivating = Boolean.FALSE.equals(request.isActive())
                && request.title() == null
                && request.priority() == null
                && request.ftUserId() == null
                && request.durationMinutes() == null
                && request.cronExpr() == null;

        String oldCron = schedule.getCronExpr();
        if (request.title() != null) {
            String title = RequestValidation.trimToNull(request.title());
            if (title == null || title.length() > 200) {
                throw ApiException.validation("title", "Tiêu đề phải từ 1 đến 200 ký tự.");
            }
            schedule.setTitle(title);
        }
        if (request.priority() != null) {
            schedule.setPriority(request.priority());
        }
        if (request.ftUserId() != null) {
            schedule.setFtUserId(request.ftUserId());
        }
        if (request.durationMinutes() != null) {
            schedule.setDurationMinutes(request.durationMinutes());
        }
        if (request.cronExpr() != null) {
            schedule.setCronExpr(RequestValidation.trimToNull(request.cronExpr()));
        }
        if (request.isActive() != null) {
            schedule.setActive(request.isActive());
        }

        // Validate resulting schedule
        OffsetDateTime now = nowUtc();
        OffsetDateTime computedNext = calculator.computeNextRunAfter(schedule.getCronExpr(), now);
        if (!isOnlyDeactivating) {
            if (userRepository.findActiveFtById(schedule.getFtUserId()).isEmpty()) {
                throw ApiException.validation(ErrorCode.INVALID_FT, "ftUserId",
                        "FT được chọn không tồn tại hoặc đã ngừng hoạt động.");
            }
        }
        if (!Boolean.TRUE.equals(schedule.getActive())) {
            schedule.setNextRunAt(null);
        } else if (schedule.getNextRunAt() == null || !schedule.getCronExpr().equals(oldCron)) {
            schedule.setNextRunAt(computedNext);
        } // else unchanged: the slot may be due and not scanned yet, moving it would lose that run
        schedule.setVersion(schedule.getVersion() + 1);

        WorkSchedule saved = scheduleRepository.saveAndFlush(schedule);
        String ftName = userRepository.findById(saved.getFtUserId()).map(AppUser::getFullName).orElse("");
        return toDto(saved, ftName);
    }

    public TicketCommandService.CreateResult runNow(
            Long scheduleId,
            ActorPrincipal actor,
            String idempotencyKeyHeader,
            String traceId
    ) {
        RequestValidation.validatePositiveId(scheduleId);
        String normKey = RequestValidation.normalizeIdempotencyKey(idempotencyKeyHeader);
        String creationKey = "L04:" + actor.userId() + ":" + normKey;
        String creationHash = keyHasher.hashRunNow(scheduleId);

        Optional<TicketCommandService.CreateResult> replay = ticketCommandService.checkReplay(creationKey, creationHash);
        if (replay.isPresent()) {
            return replay.get();
        }

        try {
            return requiresNewTx.execute(status -> {
                Optional<WorkOrder> existingInTx = workOrderRepository.findByCreationKey(creationKey);
                if (existingInTx.isPresent()) {
                    return ticketCommandService.handleExistingCreationKey(existingInTx.get(), creationHash);
                }

                WorkSchedule schedule = scheduleRepository.lockById(scheduleId)
                        .orElseThrow(() -> ApiException.notFound("Không tìm thấy lịch định kỳ."));

                log.info("SCHEDULE_RUN_NOW traceId={} triggeredByAdminId={} scheduleId={}",
                        traceId, actor.userId(), scheduleId);

                WorkOrder created = ticketCommandService.createScheduledTicketInTx(
                        schedule.getId(),
                        null, // scheduledAt is NULL for L04 run-now
                        creationKey,
                        creationHash,
                        schedule.getTitle(),
                        schedule.getPriority(),
                        schedule.getFtUserId(),
                        schedule.getDurationMinutes(),
                        nowUtc(),
                        traceId
                );
                return new TicketCommandService.CreateResult(true, ticketMapper.toDto(created));
            });
        } catch (DataIntegrityViolationException ex) {
            if (TicketCommandService.isConstraint(ex, "UK_WO_CREATE")) {
                return ticketCommandService.checkReplay(creationKey, creationHash)
                        .orElseThrow(() -> ex);
            }
            throw ex;
        }
    }

    private ScheduleDto toDto(WorkSchedule s, String ftName) {
        return new ScheduleDto(
                s.getId(),
                s.getTitle(),
                s.getPriority(),
                s.getFtUserId(),
                ftName,
                s.getDurationMinutes(),
                s.getCronExpr(),
                Boolean.TRUE.equals(s.getActive()),
                s.getNextRunAt(),
                s.getVersion()
        );
    }

    private OffsetDateTime nowUtc() {
        return OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
    }
}
