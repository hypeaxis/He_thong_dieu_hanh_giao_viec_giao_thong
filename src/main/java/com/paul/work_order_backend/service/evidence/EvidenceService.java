package com.paul.work_order_backend.service.evidence;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.common.RequestValidation;
import com.paul.work_order_backend.config.AppProperties;
import com.paul.work_order_backend.integration.storage.ObjectStore;
import com.paul.work_order_backend.integration.storage.UploadGrantStore;
import com.paul.work_order_backend.dto.evidence.UploadBatch;
import com.paul.work_order_backend.dto.evidence.UploadFileSpec;
import com.paul.work_order_backend.dto.evidence.UploadGrantDto;
import com.paul.work_order_backend.dto.evidence.UploadRequest;
import com.paul.work_order_backend.integration.storage.UploadGrant;
import com.paul.work_order_backend.entity.WoEvidence;
import com.paul.work_order_backend.repository.WoEvidenceRepository;
import com.paul.work_order_backend.entity.UserRole;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.dto.ticket.WoDetailDto;
import com.paul.work_order_backend.entity.WoEvent;
import com.paul.work_order_backend.entity.WoStatus;
import com.paul.work_order_backend.entity.WorkOrder;
import com.paul.work_order_backend.repository.WorkOrderRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

@Service
public class EvidenceService {

    private static final Pattern TMP_KEY_PATTERN =
            Pattern.compile("^tmp/(\\d{1,15})/(\\d{1,10})/(\\d{1,15})/([0-9a-fA-F\\-]{36})\\.(jpg|png)$");

    private final WorkOrderRepository workOrderRepository;
    private final WoEvidenceRepository evidenceRepository;
    private final UploadGrantStore grantStore;
    private final ObjectStore objectStore;
    private final ImageValidator imageValidator;
    private final ObjectMapper objectMapper;
    private final AppProperties properties;
    private final Clock clock;

    public EvidenceService(
            WorkOrderRepository workOrderRepository,
            WoEvidenceRepository evidenceRepository,
            UploadGrantStore grantStore,
            ObjectStore objectStore,
            ImageValidator imageValidator,
            ObjectMapper objectMapper,
            AppProperties properties,
            Clock clock
    ) {
        this.workOrderRepository = workOrderRepository;
        this.evidenceRepository = evidenceRepository;
        this.grantStore = grantStore;
        this.objectStore = objectStore;
        this.imageValidator = imageValidator;
        this.objectMapper = objectMapper;
        this.properties = properties;
        this.clock = clock;
    }

    public record PreparedImages(
            String batchId,
            List<String> finalKeys,
            List<String> tmpKeys,
            List<String> grantUuids
    ) {
        public static PreparedImages empty() {
            return new PreparedImages(null, List.of(), List.of(), List.of());
        }
    }

    @Transactional(readOnly = true)
    public WorkOrder precheckForEvidence(Long ticketId, ActorPrincipal actor, long expectedVersion) {
        RequestValidation.validatePositiveId(ticketId);
        WorkOrder wo = workOrderRepository.findById(ticketId)
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy WO."));
        if (!Objects.equals(wo.getFtUserId(), actor.userId())) {
            throw ApiException.notFound("Không tìm thấy WO.");
        }
        if (wo.getVersion() != expectedVersion) {
            throw ApiException.versionConflict("WO đã thay đổi. Hãy tải lại.", wo.getVersion());
        }
        if (wo.getStatus() != WoStatus.IN_PROGRESS) {
            throw ApiException.invalidState("Chỉ có thể thao tác bằng chứng khi WO đang IN_PROGRESS.");
        }
        return wo;
    }

    public UploadBatch issueUploadUrls(Long ticketId, ActorPrincipal actor, UploadRequest request) {
        WorkOrder wo = precheckForEvidence(ticketId, actor, request.expectedVersion());

        // Validate entire file list first
        validateUploadFiles(request.files());

        int ttlSeconds = Math.min(600, Math.max(1, properties.getStorage().getPresignTtlSeconds()));
        Duration ttl = Duration.ofSeconds(ttlSeconds);
        OffsetDateTime expiresAt = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC).plus(ttl);

        List<String> createdGrantUuids = new ArrayList<>();
        List<UploadGrantDto> uploads = new ArrayList<>();
        try {
            for (UploadFileSpec spec : request.files()) {
                String uuid = UUID.randomUUID().toString();
                String ext = "image/jpeg".equals(spec.contentType()) ? "jpg" : "png";
                String key = "tmp/" + wo.getId() + "/" + wo.getAssignmentNo() + "/" + actor.userId() + "/" + uuid + "." + ext;
                UploadGrant grant = new UploadGrant(
                        wo.getId(),
                        wo.getAssignmentNo(),
                        actor.userId(),
                        key,
                        spec.contentType(),
                        spec.sizeBytes(),
                        expiresAt
                );
                grantStore.save(uuid, grant, ttl);
                createdGrantUuids.add(uuid);

                String putUrl = objectStore.presignPut(key, spec.contentType(), ttl);
                uploads.add(new UploadGrantDto(key, putUrl, Map.of("Content-Type", spec.contentType()), expiresAt));
            }
            return new UploadBatch(uploads);
        } catch (RuntimeException ex) {
            for (String u : createdGrantUuids) {
                grantStore.deleteQuietly(u);
            }
            throw ex;
        }
    }

    private static void validateUploadFiles(List<UploadFileSpec> files) {
        if (files == null || files.isEmpty() || files.size() > 5) {
            throw ApiException.validation("files", "Cần từ 1 đến 5 tệp ảnh mỗi lần.");
        }
        for (int i = 0; i < files.size(); i++) {
            UploadFileSpec spec = files.get(i);
            String field = "files[" + i + "]";
            if (spec == null) {
                throw ApiException.validation(field, "Tệp ảnh không được null.");
            }
            if (spec.contentType() == null || spec.contentType().isBlank()) {
                throw ApiException.validation(field + ".contentType", "Cần nhập contentType.");
            }
            if (spec.sizeBytes() == null || spec.sizeBytes() < 1 || spec.sizeBytes() > ImageValidator.MAX_BYTES) {
                throw ApiException.validation(field + ".sizeBytes", "Kích thước mỗi ảnh phải từ 1 đến 5.242.880 byte.");
            }
        }
        if (!files.stream().allMatch(f -> "image/jpeg".equals(f.contentType()) || "image/png".equals(f.contentType()))) {
            throw ApiException.validation(ErrorCode.INVALID_IMAGE, "files",
                    "Chỉ hỗ trợ định dạng image/jpeg hoặc image/png.");
        }
    }

    public PreparedImages prepareImagesForComplete(
            Long ticketId,
            long assignmentNo,
            ActorPrincipal actor,
            long expectedVersion,
            List<String> rawKeys
    ) {
        if (rawKeys == null || rawKeys.isEmpty()) {
            return PreparedImages.empty();
        }
        if (rawKeys.size() > 5) {
            throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys", "Tối đa 5 ảnh cho mỗi lần nộp.");
        }

        Set<String> seen = new HashSet<>();
        List<ParsedTmpKey> parsedKeys = new ArrayList<>();
        for (String key : rawKeys) {
            if (key == null || key.isBlank() || !seen.add(key)) {
                throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                        "Danh sách khóa ảnh chứa giá trị rỗng hoặc trùng lặp.");
            }
            Matcher m = TMP_KEY_PATTERN.matcher(key);
            if (!m.matches()) {
                throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                        "Khóa ảnh không đúng định dạng do T09 cấp.");
            }
            long keyTicketId = Long.parseLong(m.group(1));
            long keyAssignNo = Long.parseLong(m.group(2));
            long keyFtId = Long.parseLong(m.group(3));
            String uuid = m.group(4);
            String ext = m.group(5);
            if (keyTicketId != ticketId || keyAssignNo != assignmentNo || keyFtId != actor.userId()) {
                throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                        "Khóa ảnh không thuộc WO, lượt hoặc nhân viên hiện tại.");
            }
            parsedKeys.add(new ParsedTmpKey(key, uuid, ext));
        }

        OffsetDateTime now = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC);
        List<UploadGrant> grants = new ArrayList<>();
        for (ParsedTmpKey pk : parsedKeys) {
            Optional<UploadGrant> grantOpt = grantStore.find(pk.uuid());
            if (grantOpt.isEmpty()) {
                // Re-check ownership/version so a race conflict isn't masked as INVALID_IMAGE
                precheckForEvidence(ticketId, actor, expectedVersion);
                throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                        "Phiếu tải ảnh tạm không tồn tại hoặc đã hết hạn.");
            }
            UploadGrant g = grantOpt.get();
            if (!pk.key().equals(g.objectKey())
                    || !Objects.equals(g.ticketId(), ticketId)
                    || g.assignmentNo() != assignmentNo
                    || !Objects.equals(g.ftUserId(), actor.userId())
                    || !g.expiresAt().isAfter(now)) {
                throw ApiException.validation(ErrorCode.INVALID_IMAGE, "imageKeys",
                        "Phiếu tải ảnh tạm không khớp hoặc đã hết hạn.");
            }
            grants.add(g);
        }

        String batchId = UUID.randomUUID().toString();
        List<String> finalKeys = new ArrayList<>();
        List<String> tmpKeys = new ArrayList<>();
        List<String> grantUuids = new ArrayList<>();

        try {
            for (int i = 0; i < parsedKeys.size(); i++) {
                ParsedTmpKey pk = parsedKeys.get(i);
                UploadGrant g = grants.get(i);
                int maxRead = (int) Math.min(ImageValidator.MAX_BYTES + 1, g.sizeBytes() + 1);
                byte[] bytes = objectStore.readBounded(pk.key(), maxRead);
                imageValidator.validateImageBytes(bytes, g.contentType(), g.sizeBytes());

                String finalKey = "final/" + ticketId + "/" + assignmentNo + "/" + batchId + "/" + pk.uuid() + "." + pk.ext();
                finalKeys.add(finalKey); // before the write, so that a half-finished one is cleaned up too
                objectStore.putObject(finalKey, bytes, g.contentType());
                long verifiedSize = objectStore.statSize(finalKey);
                if (verifiedSize != bytes.length) {
                    throw ApiException.serviceUnavailable(ErrorCode.STORAGE_UNAVAILABLE,
                            "Xác minh ảnh đã lưu thất bại.");
                }
                tmpKeys.add(pk.key());
                grantUuids.add(pk.uuid());
            }
            return new PreparedImages(batchId, finalKeys, tmpKeys, grantUuids);
        } catch (RuntimeException ex) {
            cleanupFinalKeys(finalKeys);
            if (ex instanceof ApiException api && api.getCode() == ErrorCode.INVALID_IMAGE) {
                // A competing submit may have removed the tmp image: report 404 or 409 rather than a bad image
                precheckForEvidence(ticketId, actor, expectedVersion);
            }
            throw ex;
        }
    }

    public void cleanupAfterCommit(PreparedImages prepared) {
        if (prepared == null) {
            return;
        }
        for (String uuid : prepared.grantUuids()) {
            grantStore.deleteQuietly(uuid);
        }
        for (String tmp : prepared.tmpKeys()) {
            objectStore.deleteQuietly(tmp);
        }
    }

    public void cleanupFinalKeys(List<String> finalKeys) {
        if (finalKeys == null) {
            return;
        }
        for (String key : finalKeys) {
            objectStore.deleteQuietly(key);
        }
    }

    /** Unlike the T03 view, unreadable JSON is an error here: the caller must not delete images on a guess. */
    public boolean refersToAny(WoEvidence evidence, List<String> finalKeys) {
        List<String> saved = objectMapper.readValue(evidence.getImageKeys(), new TypeReference<List<String>>() {});
        return !Collections.disjoint(saved, finalKeys);
    }

    public String serializeImageKeys(List<String> keys) {
        return objectMapper.writeValueAsString(keys == null ? List.of() : keys);
    }

    public List<WoDetailDto.EvidenceDto> buildVisibleEvidences(
            Long ticketId,
            ActorPrincipal actor,
            List<WoEvent> ticketEvents
    ) {
        List<WoEvidence> rows = (actor.role() == UserRole.FT)
                ? evidenceRepository.listByTicketAndSubmittedByOrderByAssignmentNoDesc(ticketId, actor.userId())
                : evidenceRepository.listByTicketOrderByAssignmentNoDesc(ticketId);

        Map<Long, WoEvent> reassignedByTargetTurn = new HashMap<>();
        for (WoEvent e : ticketEvents) {
            if (e.getAction() == com.paul.work_order_backend.entity.WoAction.REASSIGNED) {
                reassignedByTargetTurn.put(e.getAssignmentNo(), e);
            }
        }

        int ttlSeconds = Math.min(600, Math.max(1, properties.getStorage().getPresignTtlSeconds()));
        Duration ttl = Duration.ofSeconds(ttlSeconds);
        OffsetDateTime expiresAt = OffsetDateTime.now(clock).withOffsetSameInstant(ZoneOffset.UTC).plus(ttl);

        List<WoDetailDto.EvidenceDto> result = new ArrayList<>();
        for (WoEvidence ev : rows) {
            List<String> keys = parseImageKeys(ev.getImageKeys());
            List<WoDetailDto.EvidenceImageDto> images = new ArrayList<>();
            for (String key : keys) {
                try {
                    String getUrl = objectStore.presignGet(key, ttl);
                    images.add(new WoDetailDto.EvidenceImageDto(key, getUrl, expiresAt, null));
                } catch (RuntimeException ex) {
                    images.add(new WoDetailDto.EvidenceImageDto(key, null, null, ErrorCode.STORAGE_UNAVAILABLE.name()));
                }
            }
            // Rework event for turn n is the REASSIGNED event that opened turn n+1
            WoEvent reworkEvent = reassignedByTargetTurn.get(ev.getAssignmentNo() + 1);
            result.add(new WoDetailDto.EvidenceDto(
                    ev.getAssignmentNo(),
                    ev.getSubmittedBy(),
                    ev.getDescription(),
                    images,
                    ev.getSubmittedAt(),
                    reworkEvent != null ? reworkEvent.getReason() : null,
                    reworkEvent != null ? reworkEvent.getCreatedAt() : null
            ));
        }
        return result;
    }

    private List<String> parseImageKeys(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, new TypeReference<List<String>>() {});
        } catch (Exception ex) {
            return List.of();
        }
    }

    private record ParsedTmpKey(String key, String uuid, String ext) {
    }
}
