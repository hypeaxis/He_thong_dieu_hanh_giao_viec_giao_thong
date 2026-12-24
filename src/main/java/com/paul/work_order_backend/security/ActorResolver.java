package com.paul.work_order_backend.security;

import com.paul.work_order_backend.common.ApiException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

@Component
public class ActorResolver {

    public ActorPrincipal requireCurrentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof ActorPrincipal principal)) {
            throw ApiException.unauthenticated("Chưa xác thực hoặc phiên đăng nhập không hợp lệ.");
        }
        return principal;
    }
}
