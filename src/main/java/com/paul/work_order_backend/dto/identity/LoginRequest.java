package com.paul.work_order_backend.dto.identity;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(additionalProperties = Schema.AdditionalPropertiesValue.FALSE)
public record LoginRequest(
        @NotBlank(message = "Cần nhập tên đăng nhập.")
        @Size(min = 3, max = 64, message = "Tên đăng nhập từ 3 đến 64 ký tự.")
        String username,

        @NotBlank(message = "Cần nhập mật khẩu.")
        @Size(min = 1, max = 128, message = "Mật khẩu tối đa 128 ký tự.")
        String password
) {
    @Override
    public String toString() {
        return "LoginRequest[username=" + username + "]";
    }
}
