package com.paul.work_order_backend.controller;

import com.paul.work_order_backend.common.ApiDocs;
import com.paul.work_order_backend.common.PageDto;
import com.paul.work_order_backend.dto.history.HistoryRowDto;
import com.paul.work_order_backend.service.history.HistoryQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users/{id}/history")
@ApiDocs.BadRequest
@ApiDocs.Unauthorized
@ApiDocs.Forbidden
public class FtHistoryController {

    private final HistoryQueryService historyQueryService;

    public FtHistoryController(HistoryQueryService historyQueryService) {
        this.historyQueryService = historyQueryService;
    }

    @GetMapping
    @ApiResponse(responseCode = "200", description = "Lịch sử làm việc theo trang", useReturnTypeSchema = true)
    @ApiDocs.NotFound
    @ApiDocs.UnprocessableEntity
    @Operation(operationId = "getFtHistory", summary = "A09 · ADMIN/CD tra lịch sử làm việc của FT")
    public PageDto<HistoryRowDto> getFtHistory(
            @ApiDocs.PathId @PathVariable Long id,
            @Parameter(schema = @Schema(type = "string", format = "date"))
            @RequestParam String from,
            @Parameter(schema = @Schema(type = "string", format = "date"))
            @RequestParam String to,
            @ApiDocs.PageNumber @RequestParam(defaultValue = "0") int page,
            @ApiDocs.PageSize @RequestParam(defaultValue = "20") int size
    ) {
        return historyQueryService.getFtHistory(id, from, to, page, size);
    }
}
