package com.paul.work_order_backend.controller;

import com.paul.work_order_backend.common.ApiDocs;
import com.paul.work_order_backend.common.TraceIdFilter;
import com.paul.work_order_backend.dto.alarm.AlarmRequest;
import com.paul.work_order_backend.dto.ticket.WoDto;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.security.ActorResolver;
import com.paul.work_order_backend.service.alarm.AlarmIngressService;
import com.paul.work_order_backend.service.alarm.AlarmTxService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/alarms")
@ApiDocs.BadRequest
@ApiDocs.Unauthorized
@ApiDocs.Forbidden
@ApiDocs.UnprocessableEntity
@ApiDocs.ServiceUnavailable
public class AlarmController {

    private final AlarmIngressService alarmIngressService;
    private final ActorResolver actorResolver;

    public AlarmController(AlarmIngressService alarmIngressService, ActorResolver actorResolver) {
        this.alarmIngressService = alarmIngressService;
        this.actorResolver = actorResolver;
    }

    @PostMapping
    @ApiResponse(responseCode = "201", description = "Đã tạo WO mới", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Gắn thêm alarm hoặc trả WO hiện có", useReturnTypeSchema = true)
    @Operation(operationId = "receiveAlarm", summary = "N01 · Nhận cảnh báo mô phỏng từ nguồn")
    public ResponseEntity<WoDto> receiveAlarm(
            @Valid @RequestBody AlarmRequest request,
            HttpServletRequest httpRequest
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        AlarmTxService.IngestResult result = alarmIngressService.receiveAlarm(
                actor, request, TraceIdFilter.currentTraceId(httpRequest));
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.wo());
    }
}
