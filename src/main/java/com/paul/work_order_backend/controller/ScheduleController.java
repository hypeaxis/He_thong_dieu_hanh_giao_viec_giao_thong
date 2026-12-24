package com.paul.work_order_backend.controller;

import com.paul.work_order_backend.common.ApiDocs;
import com.paul.work_order_backend.common.EmptyRequest;
import com.paul.work_order_backend.common.PageDto;
import com.paul.work_order_backend.common.TraceIdFilter;
import com.paul.work_order_backend.dto.schedule.NewScheduleRequest;
import com.paul.work_order_backend.dto.schedule.PatchScheduleRequest;
import com.paul.work_order_backend.dto.schedule.ScheduleDto;
import com.paul.work_order_backend.dto.ticket.WoDto;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.security.ActorResolver;
import com.paul.work_order_backend.service.schedule.ScheduleService;
import com.paul.work_order_backend.service.ticket.TicketCommandService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/schedules")
@ApiDocs.BadRequest
@ApiDocs.Unauthorized
@ApiDocs.Forbidden
public class ScheduleController {

    private final ScheduleService scheduleService;
    private final ActorResolver actorResolver;

    public ScheduleController(ScheduleService scheduleService, ActorResolver actorResolver) {
        this.scheduleService = scheduleService;
        this.actorResolver = actorResolver;
    }

    @GetMapping
    @ApiResponse(responseCode = "200", description = "Danh sách lịch theo trang", useReturnTypeSchema = true)
    @Operation(operationId = "listSchedules", summary = "L01 · ADMIN liệt kê lịch định kỳ")
    public PageDto<ScheduleDto> listSchedules(
            @ApiDocs.PageNumber @RequestParam(defaultValue = "0") int page,
            @ApiDocs.PageSize @RequestParam(defaultValue = "20") int size
    ) {
        return scheduleService.listSchedules(page, size);
    }

    @PostMapping
    @ApiResponse(responseCode = "201", description = "Đã tạo lịch", useReturnTypeSchema = true)
    @ApiDocs.UnprocessableEntity
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "createSchedule", summary = "L02 · ADMIN tạo lịch định kỳ")
    public ResponseEntity<ScheduleDto> createSchedule(@Valid @RequestBody NewScheduleRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(scheduleService.createSchedule(request));
    }

    @PatchMapping("/{id}")
    @ApiResponse(responseCode = "200", description = "Đã cập nhật lịch", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @ApiDocs.Conflict
    @ApiDocs.UnprocessableEntity
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "patchSchedule", summary = "L03 · ADMIN cập nhật lịch định kỳ")
    public ScheduleDto patchSchedule(
            @ApiDocs.PathId @PathVariable Long id,
            @Valid @RequestBody PatchScheduleRequest request
    ) {
        return scheduleService.patchSchedule(id, request);
    }

    @PostMapping("/{id}/run-now")
    @ApiResponse(responseCode = "201", description = "Đã tạo WO mới", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Lặp cùng Idempotency-Key", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @ApiDocs.Conflict
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "runScheduleNow", summary = "L04 · ADMIN chạy ngay lịch định kỳ")
    public ResponseEntity<WoDto> runScheduleNow(
            @ApiDocs.PathId @PathVariable Long id,
            @ApiDocs.IdempotencyKey @RequestHeader(name = "Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody EmptyRequest request,
            HttpServletRequest httpRequest
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        TicketCommandService.CreateResult result = scheduleService.runNow(
                id, actor, idempotencyKey, TraceIdFilter.currentTraceId(httpRequest));
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.wo());
    }
}
