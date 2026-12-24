package com.paul.work_order_backend.service.push;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.entity.UserDevice;
import com.paul.work_order_backend.repository.UserDeviceRepository;
import com.paul.work_order_backend.repository.AppUserRepository;
import com.paul.work_order_backend.integration.push.PushGateway;
import com.paul.work_order_backend.integration.push.PushIntent;
import com.paul.work_order_backend.integration.push.PushMessage;
import com.paul.work_order_backend.integration.push.PushOutcome;
import com.paul.work_order_backend.integration.push.PushType;
import com.paul.work_order_backend.entity.WoStatus;
import com.paul.work_order_backend.entity.WorkOrder;
import com.paul.work_order_backend.repository.WorkOrderRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.core.task.TaskRejectedException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class PushDispatcher {

    private static final Logger log = LoggerFactory.getLogger(PushDispatcher.class);
    private static final int MAX_DEDUP_KEYS = 10_000;
    private static final Duration DEDUP_TTL = Duration.ofHours(1);

    private final PushGateway pushGateway;
    private final ThreadPoolTaskExecutor executor;
    private final WorkOrderRepository workOrderRepository;
    private final AppUserRepository userRepository;
    private final UserDeviceRepository deviceRepository;
    private final TransactionTemplate txTemplate;
    private final Clock clock;
    private final ConcurrentHashMap<String, Instant> dedupCache = new ConcurrentHashMap<>();

    public PushDispatcher(
            PushGateway pushGateway,
            @Qualifier("pushTaskExecutor") ThreadPoolTaskExecutor executor,
            WorkOrderRepository workOrderRepository,
            AppUserRepository userRepository,
            UserDeviceRepository deviceRepository,
            TransactionTemplate txTemplate,
            Clock clock
    ) {
        this.pushGateway = pushGateway;
        this.executor = executor;
        this.workOrderRepository = workOrderRepository;
        this.userRepository = userRepository;
        this.deviceRepository = deviceRepository;
        this.txTemplate = txTemplate;
        this.clock = clock;
    }

    public void dispatchAfterCommit(PushIntent intent) {
        try {
            executor.execute(() -> processWoIntent(intent));
        } catch (TaskRejectedException ex) {
            log.warn("PUSH_DELIVERY mode={} outcome=FAILED traceId={} eventId={} type={} ticketId={} userId={} errorCode=QUEUE_FULL",
                    pushGateway.mode(), intent.traceId(), intent.eventId(), intent.type(), intent.ticketId(), intent.ftUserId());
        }
    }

    public TestPushDispatchResult dispatchTestPush(Long deviceRowId, String traceId) {
        DeviceSnapshot snapshot = txTemplate.execute(status -> {
            UserDevice device = deviceRepository.findById(deviceRowId)
                    .orElseThrow(() -> ApiException.notFound("Không tìm thấy thiết bị."));
            boolean ownerActive = userRepository.findActiveById(device.getUserId()).isPresent();
            if (!Boolean.TRUE.equals(device.getActive()) || device.getPushToken() == null || !ownerActive) {
                throw ApiException.conflict(ErrorCode.DEVICE_UNAVAILABLE, "Thiết bị không hoạt động hoặc chưa có push token.");
            }
            return new DeviceSnapshot(
                    device.getId(),
                    device.getUserId(),
                    device.getDeviceId(),
                    device.getBindingId(),
                    device.getPushToken()
            );
        });

        PushMessage message = new PushMessage(
                traceId,
                null,
                PushType.TEST,
                null,
                snapshot.userId(),
                snapshot.deviceRowId(),
                snapshot.deviceId(),
                snapshot.bindingId(),
                snapshot.pushToken(),
                "WO Demo Test Push",
                "Kiểm tra kết nối thiết bị " + snapshot.deviceId(),
                Map.of("type", PushType.TEST.name())
        );

        if ("MOCK".equals(pushGateway.mode())) {
            pushGateway.send(message);
            return new TestPushDispatchResult("MOCK", "RECORDED", snapshot.deviceId());
        }

        try {
            executor.execute(() -> sendWithSnapshotCheck(message, snapshot));
            log.info("PUSH_DELIVERY mode=FCM outcome=QUEUED traceId={} type=TEST userId={} deviceRowId={}",
                    traceId, snapshot.userId(), snapshot.deviceRowId());
            return new TestPushDispatchResult("FCM", "QUEUED", snapshot.deviceId());
        } catch (TaskRejectedException ex) {
            log.warn("PUSH_DELIVERY mode=FCM outcome=FAILED traceId={} type=TEST userId={} deviceRowId={} errorCode=QUEUE_FULL",
                    traceId, snapshot.userId(), snapshot.deviceRowId());
            throw ApiException.serviceUnavailable(ErrorCode.PUSH_UNAVAILABLE, "Hàng đợi gửi thông báo đang đầy.");
        }
    }

    private void processWoIntent(PushIntent intent) {
        try {
            TargetResolution resolution = txTemplate.execute(status -> resolveTargets(intent));
            if (resolution == null || resolution.stale()) {
                log.info("PUSH_DELIVERY mode={} outcome=SKIPPED_STALE traceId={} eventId={} type={} ticketId={} userId={}",
                        pushGateway.mode(), intent.traceId(), intent.eventId(), intent.type(), intent.ticketId(), intent.ftUserId());
                return;
            }
            if (resolution.targets().isEmpty()) {
                log.info("PUSH_DELIVERY mode={} outcome=NO_TARGET traceId={} eventId={} type={} ticketId={} userId={}",
                        pushGateway.mode(), intent.traceId(), intent.eventId(), intent.type(), intent.ticketId(), intent.ftUserId());
                return;
            }
            Map<String, String> data = new LinkedHashMap<>();
            data.put("type", intent.type().name());
            data.put("ticketId", String.valueOf(intent.ticketId()));
            data.put("eventId", String.valueOf(intent.eventId()));
            data.put("woCode", intent.woCode());
            data.put("priority", intent.priority().name());

            String title = intent.woCode() + " [" + intent.priority().name() + "]";
            String body = intent.title();

            for (DeviceSnapshot target : resolution.targets()) {
                String dedupKey = intent.eventId() + ":" + target.deviceRowId() + ":" + target.bindingId();
                if (!markDedupIfNew(dedupKey)) {
                    continue;
                }
                PushMessage msg = new PushMessage(
                        intent.traceId(),
                        intent.eventId(),
                        intent.type(),
                        intent.ticketId(),
                        target.userId(),
                        target.deviceRowId(),
                        target.deviceId(),
                        target.bindingId(),
                        target.pushToken(),
                        title,
                        body,
                        data
                );
                sendWithSnapshotCheck(msg, target);
            }
        } catch (Exception ex) {
            log.error("PUSH_DELIVERY mode={} outcome=FAILED traceId={} eventId={} type={} ticketId={} userId={} errorCode={}",
                    pushGateway.mode(), intent.traceId(), intent.eventId(), intent.type(),
                    intent.ticketId(), intent.ftUserId(), ex.getClass().getSimpleName());
        }
    }

    private void sendWithSnapshotCheck(PushMessage msg, DeviceSnapshot snapshot) {
        Boolean stillValid = txTemplate.execute(status -> {
            Optional<UserDevice> opt = deviceRepository.findById(snapshot.deviceRowId());
            if (opt.isEmpty()) {
                return false;
            }
            UserDevice current = opt.get();
            return Boolean.TRUE.equals(current.getActive())
                    && Objects.equals(current.getUserId(), snapshot.userId())
                    && Objects.equals(current.getBindingId(), snapshot.bindingId())
                    && Objects.equals(current.getPushToken(), snapshot.pushToken());
        });
        if (!Boolean.TRUE.equals(stillValid)) {
            log.info("PUSH_DELIVERY mode={} outcome=SKIPPED_STALE traceId={} eventId={} type={} ticketId={} userId={} deviceRowId={}",
                    pushGateway.mode(), msg.traceId(), msg.eventId(), msg.type(), msg.ticketId(), msg.userId(), msg.deviceRowId());
            return;
        }

        PushGateway.PushSendResult result = pushGateway.send(msg);
        if (result.outcome() == PushOutcome.UNREGISTERED) {
            txTemplate.executeWithoutResult(status -> {
                deviceRepository.lockById(snapshot.deviceRowId()).ifPresent(current -> {
                    if (Objects.equals(current.getUserId(), snapshot.userId())
                            && Objects.equals(current.getBindingId(), snapshot.bindingId())
                            && Objects.equals(current.getPushToken(), snapshot.pushToken())) {
                        current.setPushToken(null);
                        current.setActive(Boolean.FALSE);
                        deviceRepository.save(current);
                    }
                });
            });
        }
    }

    private TargetResolution resolveTargets(PushIntent intent) {
        Optional<WorkOrder> woOpt = workOrderRepository.findById(intent.ticketId());
        if (woOpt.isEmpty()) {
            return new TargetResolution(true, List.of());
        }
        WorkOrder wo = woOpt.get();
        if (intent.type() == PushType.CLOSED) {
            if (wo.getStatus() != WoStatus.CLOSED || !Objects.equals(wo.getFtUserId(), intent.ftUserId())) {
                return new TargetResolution(true, List.of());
            }
        } else {
            if (wo.getAssignmentNo() != intent.assignmentNo() || !Objects.equals(wo.getFtUserId(), intent.ftUserId())) {
                return new TargetResolution(true, List.of());
            }
        }
        if (userRepository.findActiveById(intent.ftUserId()).isEmpty()) {
            return new TargetResolution(false, List.of());
        }
        List<DeviceSnapshot> targets = deviceRepository.listActiveTargets(intent.ftUserId()).stream()
                .map(d -> new DeviceSnapshot(d.getId(), d.getUserId(), d.getDeviceId(), d.getBindingId(), d.getPushToken()))
                .toList();
        return new TargetResolution(false, targets);
    }

    private boolean markDedupIfNew(String key) {
        Instant now = clock.instant();
        if (dedupCache.size() >= MAX_DEDUP_KEYS) {
            dedupCache.entrySet().removeIf(e -> e.getValue().plus(DEDUP_TTL).isBefore(now));
            if (dedupCache.size() >= MAX_DEDUP_KEYS) {
                dedupCache.clear();
            }
        }
        Instant existing = dedupCache.putIfAbsent(key, now);
        if (existing == null) {
            return true;
        }
        if (existing.plus(DEDUP_TTL).isBefore(now)) {
            dedupCache.put(key, now);
            return true;
        }
        return false;
    }

    public record TestPushDispatchResult(String mode, String result, String deviceId) {
    }

    private record DeviceSnapshot(Long deviceRowId, Long userId, String deviceId, String bindingId, String pushToken) {
    }

    private record TargetResolution(boolean stale, List<DeviceSnapshot> targets) {
    }
}
