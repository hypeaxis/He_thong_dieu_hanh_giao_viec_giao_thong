package com.paul.work_order_backend.common;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Documentation shared by the 26 APIs in /v3/api-docs. Nothing here validates or changes a request:
 * the same limits are enforced by {@link RequestValidation} and the services.
 */
public final class ApiDocs {

    private static final String JSON = "application/json";

    private ApiDocs() {
    }

    @ApiResponse(responseCode = "400", description = "Sai cú pháp, kiểu dữ liệu, trường thừa hoặc tham số",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface BadRequest {
    }

    @ApiResponse(responseCode = "401", description = "Chưa xác thực hoặc token không hợp lệ",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Unauthorized {
    }

    @ApiResponse(responseCode = "403", description = "Không đủ quyền thực hiện thao tác",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Forbidden {
    }

    @ApiResponse(responseCode = "404", description = "Không tìm thấy hoặc ngoài phạm vi quyền",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface NotFound {
    }

    @ApiResponse(responseCode = "409", description = "Xung đột version, trạng thái hoặc khóa",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Conflict {
    }

    @ApiResponse(responseCode = "422", description = "Vi phạm quy tắc dữ liệu nghiệp vụ",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface UnprocessableEntity {
    }

    @ApiResponse(responseCode = "503", description = "WRITE_BUSY, STORAGE_UNAVAILABLE hoặc PUSH_UNAVAILABLE",
            content = @Content(mediaType = JSON, schema = @Schema(implementation = ApiError.class)))
    @Target({ElementType.TYPE, ElementType.METHOD})
    @Retention(RetentionPolicy.RUNTIME)
    public @interface ServiceUnavailable {
    }

    @Parameter(description = "Khóa nội bộ, số nguyên dương tối đa 15 chữ số",
            schema = @Schema(type = "integer", format = "int64", minimum = "1", maximum = "999999999999999"))
    @Target(ElementType.PARAMETER)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface PathId {
    }

    @Parameter(description = "Số trang bắt đầu từ 0",
            schema = @Schema(type = "integer", minimum = "0", defaultValue = "0"))
    @Target(ElementType.PARAMETER)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface PageNumber {
    }

    @Parameter(description = "Kích thước trang",
            schema = @Schema(type = "integer", minimum = "1", maximum = "100", defaultValue = "20"))
    @Target(ElementType.PARAMETER)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface PageSize {
    }

    @Parameter(description = "UUID mới cho mỗi ý định tạo WO", schema = @Schema(type = "string", format = "uuid"))
    @Target(ElementType.PARAMETER)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface IdempotencyKey {
    }
}
