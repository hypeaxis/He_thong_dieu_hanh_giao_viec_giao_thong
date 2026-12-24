package com.paul.work_order_backend.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.stream.Stream;
import org.springframework.util.NumberUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

/**
 * Checks the path ID and the Idempotency-Key after the role and before the body, so that their 400 comes
 * before a 422 from the body (QUYET-DINH-NAM.md, D1).
 */
public class PathIdAndKeyInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (request.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) instanceof Map<?, ?> path
                && path.get("id") instanceof String id) {
            RequestValidation.validatePositiveId(parse(id));
        }
        if (handler instanceof HandlerMethod method && Stream.of(method.getMethodParameters())
                .anyMatch(p -> p.hasParameterAnnotation(ApiDocs.IdempotencyKey.class))) {
            RequestValidation.normalizeIdempotencyKey(request.getHeader("Idempotency-Key"));
        }
        return true;
    }

    /** Reads the ID the way Spring converts it for the controller; null when it is not a whole number. */
    private static Long parse(String id) {
        try {
            return NumberUtils.parseNumber(id, Long.class);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
