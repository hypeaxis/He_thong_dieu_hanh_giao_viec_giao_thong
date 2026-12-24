package com.paul.work_order_backend.common;

import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.data.domain.PageRequest;

public final class RequestValidation {

    private static final Pattern UUID_36 =
            Pattern.compile("[0-9a-fA-F]{8}(-[0-9a-fA-F]{4}){3}-[0-9a-fA-F]{12}");

    private RequestValidation() {
    }

    public static void validatePageAndSize(int page, int size) {
        if (page < 0) {
            throw ApiException.badRequest("Tham số page phải lớn hơn hoặc bằng 0.");
        }
        if (size < 1 || size > 100) {
            throw ApiException.badRequest("Tham số size phải nằm trong khoảng 1 đến 100.");
        }
    }

    /**
     * The contract puts no upper limit on page, but a row offset is an int. No table comes near that size,
     * so any page beyond it is read as the last page an offset can express: empty, with the real total.
     */
    public static PageRequest pageRequest(int page, int size) {
        return PageRequest.of(Math.min(page, Integer.MAX_VALUE / size - 1), size);
    }

    public static void validatePositiveId(Long id) {
        if (id == null || id < 1 || id > 999_999_999_999_999L) {
            throw ApiException.badRequest("ID phải là số nguyên dương tối đa 15 chữ số.");
        }
    }

    public static String normalizeIdempotencyKey(String header) {
        if (header == null || header.isBlank()) {
            throw ApiException.badRequest("Thiếu header Idempotency-Key.");
        }
        String key = header.trim();
        if (!UUID_36.matcher(key).matches()) {
            throw ApiException.badRequest("Header Idempotency-Key phải là UUID đủ 36 ký tự.");
        }
        return key.toLowerCase(Locale.ROOT);
    }

    public static String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
