package com.paul.work_order_backend.controller;

import com.paul.work_order_backend.common.ApiDocs;
import com.paul.work_order_backend.common.PageDto;
import com.paul.work_order_backend.common.TraceIdFilter;
import com.paul.work_order_backend.dto.ticket.ApproveRequest;
import com.paul.work_order_backend.dto.ticket.AssignRequest;
import com.paul.work_order_backend.dto.ticket.CreateTicketRequest;
import com.paul.work_order_backend.dto.ticket.ReasonRequest;
import com.paul.work_order_backend.dto.ticket.ReturnReceipt;
import com.paul.work_order_backend.dto.ticket.VersionRequest;
import com.paul.work_order_backend.dto.ticket.WoDetailDto;
import com.paul.work_order_backend.dto.ticket.WoDto;
import com.paul.work_order_backend.entity.Priority;
import com.paul.work_order_backend.entity.WoSource;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.security.ActorResolver;
import com.paul.work_order_backend.service.ticket.TicketCommandService;
import com.paul.work_order_backend.service.ticket.TicketQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tickets")
@ApiDocs.BadRequest
@ApiDocs.Unauthorized
@ApiDocs.Forbidden
public class TicketController {

    private final TicketCommandService commandService;
    private final TicketQueryService queryService;
    private final ActorResolver actorResolver;

    public TicketController(
            TicketCommandService commandService,
            TicketQueryService queryService,
            ActorResolver actorResolver
    ) {
        this.commandService = commandService;
        this.queryService = queryService;
        this.actorResolver = actorResolver;
    }

    @PostMapping
    @ApiResponse(responseCode = "201", description = "Đã tạo WO mới", useReturnTypeSchema = true)
    @ApiResponse(responseCode = "200", description = "Lặp cùng Idempotency-Key và nội dung", useReturnTypeSchema = true)
    @ApiDocs.Conflict
    @ApiDocs.UnprocessableEntity
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "createTicket", summary = "T01 · CD tạo WO thủ công")
    public ResponseEntity<WoDto> createTicket(
            @ApiDocs.IdempotencyKey @RequestHeader(name = "Idempotency-Key") String idempotencyKey,
            @Valid @RequestBody CreateTicketRequest request,
            HttpServletRequest httpRequest
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        TicketCommandService.CreateResult result = commandService.createManualTicket(
                actor, idempotencyKey, request, TraceIdFilter.currentTraceId(httpRequest));
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.wo());
    }

    @GetMapping
    @ApiResponse(responseCode = "200", description = "Danh sách WO theo trang", useReturnTypeSchema = true)
    @Operation(operationId = "listTickets", summary = "T02 · Liệt kê WO có phân trang theo quyền")
    public PageDto<WoDto> listTickets(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) WoSource source,
            @RequestParam(required = false) Priority priority,
            @Parameter(schema = @Schema(type = "integer", format = "int64", minimum = "1"))
            @RequestParam(required = false) Long ftUserId,
            @RequestParam(required = false) String woCode,
            @RequestParam(required = false) Boolean overdue,
            @Parameter(schema = @Schema(type = "string", allowableValues = {"priority,asc", "createdAt,desc"}))
            @RequestParam(required = false) String sort,
            @ApiDocs.PageNumber @RequestParam(defaultValue = "0") int page,
            @ApiDocs.PageSize @RequestParam(defaultValue = "20") int size
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return queryService.listTickets(actor, status, source, priority, ftUserId, woCode, overdue, sort, page, size);
    }

    @GetMapping("/{id}")
    @ApiResponse(responseCode = "200", description = "Chi tiết WO", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @ApiDocs.Conflict
    @Operation(operationId = "getTicket", summary = "T03 · Chi tiết một WO (không phân trang)")
    public WoDetailDto getTicket(
            @ApiDocs.PathId @PathVariable Long id
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return queryService.getTicket(id, actor);
    }

    @PostMapping("/{id}/assign")
    @ApiResponse(responseCode = "200", description = "Đã giao WO", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @ApiDocs.Conflict
    @ApiDocs.UnprocessableEntity
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "assign", summary = "T04 · CD giao WO cho FT")
    public WoDto assign(
            @ApiDocs.PathId @PathVariable Long id,
            @Valid @RequestBody AssignRequest request,
            HttpServletRequest httpRequest
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return commandService.assign(id, actor, request, TraceIdFilter.currentTraceId(httpRequest));
    }

    @PostMapping("/{id}/reject")
    @ApiDocs.NotFound
    @ApiDocs.Conflict
    @ApiDocs.UnprocessableEntity
    @ApiDocs.ServiceUnavailable
    @Operation(
            operationId = "reject",
            summary = "T05 · CD từ chối tiếp nhận hoặc FT từ chối nhận việc",
            responses = @ApiResponse(
                    responseCode = "200",
                    description = "WoDto cho CD, ReturnReceipt ba trường cho FT",
                    content = @Content(schema = @Schema(oneOf = {WoDto.class, ReturnReceipt.class}))
            )
    )
    public Object reject(
            @ApiDocs.PathId @PathVariable Long id,
            @Valid @RequestBody ReasonRequest request
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return commandService.reject(id, actor, request);
    }

    @PostMapping("/{id}/accept")
    @ApiResponse(responseCode = "200", description = "Đã nhận việc", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @ApiDocs.Conflict
    @ApiDocs.UnprocessableEntity
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "accept", summary = "T06 · FT nhận việc")
    public WoDto accept(
            @ApiDocs.PathId @PathVariable Long id,
            @Valid @RequestBody VersionRequest request
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return commandService.accept(id, actor, request);
    }

    @PostMapping("/{id}/pause")
    @ApiResponse(responseCode = "200", description = "Đã tạm dừng", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @ApiDocs.Conflict
    @ApiDocs.UnprocessableEntity
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "pause", summary = "T07 · FT tạm dừng thực hiện")
    public WoDto pause(
            @ApiDocs.PathId @PathVariable Long id,
            @Valid @RequestBody ReasonRequest request
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return commandService.pause(id, actor, request);
    }

    @PostMapping("/{id}/resume")
    @ApiResponse(responseCode = "200", description = "Đã tiếp tục", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @ApiDocs.Conflict
    @ApiDocs.UnprocessableEntity
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "resume", summary = "T08 · FT tiếp tục thực hiện")
    public WoDto resume(
            @ApiDocs.PathId @PathVariable Long id,
            @Valid @RequestBody VersionRequest request
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return commandService.resume(id, actor, request);
    }

    @PostMapping("/{id}/approve")
    @ApiResponse(responseCode = "200", description = "Đã xử lý phê duyệt", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @ApiDocs.Conflict
    @ApiDocs.UnprocessableEntity
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "approve", summary = "T11 · CD duyệt hoặc yêu cầu làm lại",
            requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true, content = @Content(
                    schema = @Schema(oneOf = {ApproveRequest.Ok.class, ApproveRequest.NotOk.class}))))
    public WoDto approve(
            @ApiDocs.PathId @PathVariable Long id,
            @Valid @RequestBody ApproveRequest request,
            HttpServletRequest httpRequest
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return commandService.approve(id, actor, request, TraceIdFilter.currentTraceId(httpRequest));
    }
}
