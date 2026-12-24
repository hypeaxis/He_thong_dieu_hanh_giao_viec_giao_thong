package com.paul.work_order_backend.common;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.core.DefaultParameterNameDiscoverer;
import org.springframework.core.MethodParameter;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Rejects query parameters an API does not declare (04-API-CONTRACT section 8, rule 5).
 * The allowed names of each API are the {@link RequestParam} arguments of its controller method.
 */
public class UnknownQueryParamInterceptor implements HandlerInterceptor {

    private static final String API_PACKAGE = "com.paul.work_order_backend.";

    private final Map<HandlerMethod, Set<String>> allowedByHandler = new ConcurrentHashMap<>();

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if (handler instanceof HandlerMethod method && method.getBeanType().getName().startsWith(API_PACKAGE)) {
            Set<String> allowed = allowedByHandler.computeIfAbsent(method, UnknownQueryParamInterceptor::declaredNames);
            if (!allowed.containsAll(request.getParameterMap().keySet())) {
                throw ApiException.badRequest("API này không hỗ trợ một hoặc nhiều tham số truy vấn đã gửi.");
            }
        }
        return true;
    }

    private static Set<String> declaredNames(HandlerMethod method) {
        return Stream.of(method.getMethodParameters())
                .filter(p -> p.hasParameterAnnotation(RequestParam.class))
                .map(UnknownQueryParamInterceptor::nameOf)
                .collect(Collectors.toUnmodifiableSet());
    }

    private static String nameOf(MethodParameter parameter) {
        String explicit = parameter.getParameterAnnotation(RequestParam.class).name();
        if (!explicit.isEmpty()) {
            return explicit;
        }
        parameter.initParameterNameDiscovery(new DefaultParameterNameDiscoverer());
        return parameter.getParameterName();
    }
}
