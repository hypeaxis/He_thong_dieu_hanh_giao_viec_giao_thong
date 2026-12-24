package com.paul.work_order_backend.dto.identity;

import com.paul.work_order_backend.entity.AppUser;
import com.paul.work_order_backend.entity.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE,
        requiredProperties = {"id", "username", "fullName", "phone", "role", "isActive"})
public record UserDto(
        Long id,
        String username,
        String fullName,
        @Schema(nullable = true)
        String phone,
        UserRole role,
        boolean isActive
) {
    public static UserDto from(AppUser user, boolean maskPhone) {
        return new UserDto(
                user.getId(),
                user.getUsername(),
                user.getFullName(),
                maskPhone ? null : user.getPhone(),
                user.getRole(),
                Boolean.TRUE.equals(user.getActive())
        );
    }
}
