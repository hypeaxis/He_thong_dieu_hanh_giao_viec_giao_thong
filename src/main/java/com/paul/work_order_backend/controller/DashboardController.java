package com.paul.work_order_backend.controller;

import com.paul.work_order_backend.common.ApiDocs;
import com.paul.work_order_backend.dto.dashboard.SummaryDto;
import com.paul.work_order_backend.service.dashboard.SummaryQueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/dashboard")
@ApiDocs.BadRequest
@ApiDocs.Unauthorized
@ApiDocs.Forbidden
public class DashboardController {

    private final SummaryQueryService summaryQueryService;

    public DashboardController(SummaryQueryService summaryQueryService) {
        this.summaryQueryService = summaryQueryService;
    }

    @GetMapping("/summary")
    @ApiResponse(responseCode = "200", description = "Số liệu đủ khóa", useReturnTypeSchema = true)
    @Operation(operationId = "getSummary", summary = "D01 · Thống kê tổng hợp WO")
    public SummaryDto getSummary() {
        return summaryQueryService.getSummary();
    }
}
