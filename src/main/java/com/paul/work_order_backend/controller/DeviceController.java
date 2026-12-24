package com.paul.work_order_backend.controller;

import com.paul.work_order_backend.common.ApiDocs;
import com.paul.work_order_backend.common.EmptyRequest;
import com.paul.work_order_backend.common.PageDto;
import com.paul.work_order_backend.common.TraceIdFilter;
import com.paul.work_order_backend.dto.device.DeviceDto;
import com.paul.work_order_backend.dto.device.RegisterDeviceRequest;
import com.paul.work_order_backend.dto.device.RegisteredDeviceDto;
import com.paul.work_order_backend.dto.device.TestPushResult;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.security.ActorResolver;
import com.paul.work_order_backend.service.device.DeviceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@ApiDocs.BadRequest
@ApiDocs.Unauthorized
@ApiDocs.Forbidden
public class DeviceController {

    private final DeviceService deviceService;
    private final ActorResolver actorResolver;

    public DeviceController(DeviceService deviceService, ActorResolver actorResolver) {
        this.deviceService = deviceService;
        this.actorResolver = actorResolver;
    }

    @PostMapping("/devices")
    @ApiResponse(responseCode = "200", description = "Đã đăng ký, cấp bindingId mới", useReturnTypeSchema = true)
    @ApiDocs.Conflict
    @ApiDocs.UnprocessableEntity
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "registerDevice", summary = "A05 · FT đăng ký thiết bị kèm registrationSeq")
    public RegisteredDeviceDto registerDevice(@Valid @RequestBody RegisterDeviceRequest request) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return deviceService.registerDevice(actor, request);
    }

    @GetMapping("/users/{id}/devices")
    @ApiResponse(responseCode = "200", description = "Danh sách thiết bị theo trang", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @Operation(operationId = "listDevices", summary = "A06 · ADMIN liệt kê thiết bị của nhân viên")
    public PageDto<DeviceDto> listDevices(
            @ApiDocs.PathId @PathVariable Long id,
            @ApiDocs.PageNumber @RequestParam(defaultValue = "0") int page,
            @ApiDocs.PageSize @RequestParam(defaultValue = "20") int size
    ) {
        return deviceService.listDevices(id, page, size);
    }

    @DeleteMapping("/devices/{id}")
    @ApiResponse(responseCode = "204", description = "Đã gỡ liên kết thiết bị", content = @Content)
    @ApiDocs.NotFound
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "removeDevice", summary = "A07 · ADMIN gỡ liên kết thiết bị")
    public ResponseEntity<Void> removeDevice(@ApiDocs.PathId @PathVariable Long id) {
        deviceService.removeDevice(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/devices/{id}/test-push")
    @ApiResponse(responseCode = "202", description = "Đã ghi nhận yêu cầu gửi thử", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @ApiDocs.Conflict
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "testPush", summary = "A08 · ADMIN gửi push thử tới thiết bị")
    public ResponseEntity<TestPushResult> testPush(
            @ApiDocs.PathId @PathVariable Long id,
            @Valid @RequestBody EmptyRequest request,
            HttpServletRequest httpRequest
    ) {
        TestPushResult result = deviceService.testPush(id, TraceIdFilter.currentTraceId(httpRequest));
        return ResponseEntity.status(HttpStatus.ACCEPTED).body(result);
    }
}
