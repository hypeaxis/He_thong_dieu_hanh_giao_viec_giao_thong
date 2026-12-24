package com.paul.work_order_backend.dto.identity;

import com.paul.work_order_backend.entity.UserRole;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record CreateUserRequest(
        @NotBlank(message = "Cần nhập tên đăng nhập.")
        @Size(min = 3, max = 64, message = "Tên đăng nhập từ 3 đến 64 ký tự.")
        @Schema(pattern = "^[a-zA-Z0-9._-]+$")
        String username,

        @NotBlank(message = "Cần nhập họ tên.")
        @Size(min = 1, max = 160, message = "Họ tên từ 1 đến 160 ký tự.")
        String fullName,

        @Size(max = 32, message = "Số điện thoại tối đa 32 ký tự.")
        @Schema(nullable = true)
        String phone,

        @NotNull(message = "Cần chọn vai trò.")
        @Schema(implementation = String.class, allowableValues = {"CD", "FT"})
        UserRole role,

        @NotNull(message = "Cần nhập mật khẩu.")
        @Size(min = 12, max = 128, message = "Mật khẩu phải từ 12 đến 128 ký tự.")
        String password
) {
    @Override
    public String toString() {
        return "CreateUserRequest[username=" + username + ", role=" + role + "]";
    }
}
