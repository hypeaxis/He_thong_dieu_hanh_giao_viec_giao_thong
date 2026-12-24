package com.paul.work_order_backend.security;

import com.paul.work_order_backend.entity.UserRole;

public record ActorPrincipal(
        Long userId,
        String username,
        String fullName,
        UserRole role
) {
}
