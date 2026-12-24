package com.paul.work_order_backend.service.device;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.common.PageDto;
import com.paul.work_order_backend.common.RequestValidation;
import com.paul.work_order_backend.dto.device.DeviceDto;
import com.paul.work_order_backend.dto.device.RegisterDeviceRequest;
import com.paul.work_order_backend.dto.device.RegisteredDeviceDto;
import com.paul.work_order_backend.dto.device.TestPushResult;
import com.paul.work_order_backend.entity.UserDevice;
import com.paul.work_order_backend.repository.UserDeviceRepository;
import com.paul.work_order_backend.repository.AppUserRepository;
import com.paul.work_order_backend.service.push.PushDispatcher;
import com.paul.work_order_backend.security.ActorPrincipal;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class DeviceService {

    private final UserDeviceRepository deviceRepository;
    private final AppUserRepository userRepository;
    private final PushDispatcher pushDispatcher;
    private final TransactionTemplate requiresNewTx;
    private final Clock clock;

    public DeviceService(
            UserDeviceRepository deviceRepository,
            AppUserRepository userRepository,
            PushDispatcher pushDispatcher,
            PlatformTransactionManager txManager,
            Clock clock
    ) {
        this.deviceRepository = deviceRepository;
        this.userRepository = userRepository;
        this.pushDispatcher = pushDispatcher;
        this.requiresNewTx = new TransactionTemplate(txManager);
        this.requiresNewTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        this.clock = clock;
    }

    public RegisteredDeviceDto registerDevice(ActorPrincipal actor, RegisterDeviceRequest request) {
        String deviceId = RequestValidation.trimToNull(request.deviceId());
        String deviceName = RequestValidation.trimToNull(request.deviceName());
        if (deviceId == null || deviceId.length() > 128) {
            throw ApiException.validation("deviceId", "deviceId phải từ 1 đến 128 ký tự.");
        }
        if (deviceName == null || deviceName.length() > 160) {
            throw ApiException.validation("deviceName", "deviceName phải từ 1 đến 160 ký tự.");
        }
        // pushToken is NOT trimmed per spec
        String pushToken = request.pushToken();
        if (pushToken != null && (pushToken.isEmpty() || pushToken.length() > 1000)) {
            throw ApiException.validation("pushToken", "pushToken phải từ 1 đến 1000 ký tự hoặc null.");
        }
        long seq = request.registrationSeq().longValueExact();

        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                return requiresNewTx.execute(status -> doRegisterInTx(
                        actor.userId(), deviceId, deviceName, request, pushToken, seq));
            } catch (DataIntegrityViolationException ex) {
                if (attempt == 1) {
                    throw ApiException.conflict(ErrorCode.DEVICE_UNAVAILABLE,
                            "Xung đột đăng ký thiết bị, vui lòng thử lại.");
                }
            }
        }
        throw ApiException.conflict(ErrorCode.DEVICE_UNAVAILABLE, "Không thể đăng ký thiết bị.");
    }

    private RegisteredDeviceDto doRegisterInTx(
            Long userId,
            String deviceId,
            String deviceName,
            RegisterDeviceRequest request,
            String pushToken,
            long seq
    ) {
        List<Long> conflictingIds = deviceRepository.findConflictingIds(deviceId, pushToken);
        List<UserDevice> locked = conflictingIds.isEmpty()
                ? List.of()
                : deviceRepository.lockAllByIdOrderByIdAsc(conflictingIds);

        UserDevice target = null;
        for (UserDevice d : locked) {
            if (deviceId.equals(d.getDeviceId())) {
                target = d;
                break;
            }
        }

        long currentSeq = target != null ? target.getRegistrationSeq() : 0L;
        if (seq <= currentSeq) {
            throw ApiException.conflict(ErrorCode.STALE_DEVICE_REGISTRATION,
                    "Yêu cầu đăng ký thiết bị đã cũ.");
        }

        // Only AFTER passing registrationSeq check, revoke conflicting token on any other row
        if (pushToken != null) {
            boolean flushed = false;
            for (UserDevice other : locked) {
                if (target != null && Objects.equals(other.getId(), target.getId())) {
                    continue;
                }
                if (pushToken.equals(other.getPushToken())) {
                    other.setPushToken(null);
                    other.setActive(Boolean.FALSE);
                    deviceRepository.save(other);
                    flushed = true;
                }
            }
            if (flushed) {
                deviceRepository.flush();
            }
        }

        OffsetDateTime now = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
        if (target == null) {
            target = new UserDevice();
            target.setDeviceId(deviceId);
        }
        target.setUserId(userId);
        target.setDeviceName(deviceName);
        target.setPlatform(request.platform());
        target.setPushToken(pushToken);
        target.setActive(Boolean.TRUE);
        target.setLastSeenAt(now);
        target.setBindingId(UUID.randomUUID().toString());
        target.setRegistrationSeq(seq);

        UserDevice saved = deviceRepository.saveAndFlush(target);
        return RegisteredDeviceDto.from(saved);
    }

    @Transactional
    public void revokeOnLogout(Long userId, String deviceId, String bindingId) {
        deviceRepository.findBindingForUpdate(userId, deviceId, bindingId).ifPresent(device -> {
            device.setPushToken(null);
            device.setActive(Boolean.FALSE);
            deviceRepository.save(device);
        });
    }

    @Transactional(readOnly = true)
    public PageDto<DeviceDto> listDevices(Long userId, int page, int size) {
        RequestValidation.validatePositiveId(userId);
        RequestValidation.validatePageAndSize(page, size);
        if (!userRepository.existsById(userId)) {
            throw ApiException.notFound("Không tìm thấy nhân viên.");
        }
        Page<UserDevice> result = deviceRepository.findByUserIdOrderByIdAsc(userId, RequestValidation.pageRequest(page, size));
        List<DeviceDto> items = result.getContent().stream().map(DeviceDto::from).toList();
        return new PageDto<>(items, page, size, result.getTotalElements());
    }

    @Transactional
    public void removeDevice(Long deviceRowId) {
        RequestValidation.validatePositiveId(deviceRowId);
        UserDevice device = deviceRepository.lockById(deviceRowId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy thiết bị."));
        device.setPushToken(null);
        device.setActive(Boolean.FALSE);
        deviceRepository.save(device);
    }

    public TestPushResult testPush(Long deviceRowId, String traceId) {
        RequestValidation.validatePositiveId(deviceRowId);
        PushDispatcher.TestPushDispatchResult res = pushDispatcher.dispatchTestPush(deviceRowId, traceId);
        return new TestPushResult(res.mode(), res.result(), res.deviceId());
    }
}
