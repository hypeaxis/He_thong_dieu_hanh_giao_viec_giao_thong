package com.paul.work_order_backend.common;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = {"items", "page", "size", "total"})
public record PageDto<T>(
        List<T> items,
        @Schema(minimum = "0")
        int page,
        @Schema(minimum = "1", maximum = "100")
        int size,
        @Schema(minimum = "0")
        long total
) {
    public PageDto {
        items = items == null ? List.of() : List.copyOf(items);
    }
}
