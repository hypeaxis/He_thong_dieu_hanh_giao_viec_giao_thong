package com.paul.work_order_backend.controller;

import com.paul.work_order_backend.common.ApiDocs;
import com.paul.work_order_backend.dto.evidence.CompleteRequest;
import com.paul.work_order_backend.dto.evidence.UploadBatch;
import com.paul.work_order_backend.dto.evidence.UploadRequest;
import com.paul.work_order_backend.dto.ticket.WoDto;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.security.ActorResolver;
import com.paul.work_order_backend.service.evidence.EvidenceService;
import com.paul.work_order_backend.service.ticket.TicketCommandService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/tickets/{id}")
@ApiDocs.BadRequest
@ApiDocs.Unauthorized
@ApiDocs.Forbidden
@ApiDocs.NotFound
@ApiDocs.Conflict
@ApiDocs.UnprocessableEntity
@ApiDocs.ServiceUnavailable
public class EvidenceController {

    private final EvidenceService evidenceService;
    private final TicketCommandService ticketCommandService;
    private final ActorResolver actorResolver;

    public EvidenceController(
            EvidenceService evidenceService,
            TicketCommandService ticketCommandService,
            ActorResolver actorResolver
    ) {
        this.evidenceService = evidenceService;
        this.ticketCommandService = ticketCommandService;
        this.actorResolver = actorResolver;
    }

    @PostMapping("/evidence-upload-urls")
    @ApiResponse(responseCode = "200", description = "URL PUT tạm theo thứ tự files", useReturnTypeSchema = true)
    @Operation(operationId = "issueUploadUrls", summary = "T09 · FT xin 1-5 URL tải ảnh lên")
    public UploadBatch issueUploadUrls(
            @ApiDocs.PathId @PathVariable Long id,
            @Valid @RequestBody UploadRequest request
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return evidenceService.issueUploadUrls(id, actor, request);
    }

    @PostMapping("/complete")
    @ApiResponse(responseCode = "200", description = "Đã nộp bằng chứng, chờ CD duyệt", useReturnTypeSchema = true)
    @Operation(operationId = "complete", summary = "T10 · FT nộp bằng chứng hoàn thành")
    public WoDto complete(
            @ApiDocs.PathId @PathVariable Long id,
            @Valid @RequestBody CompleteRequest request
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return ticketCommandService.complete(id, actor, request);
    }
}
