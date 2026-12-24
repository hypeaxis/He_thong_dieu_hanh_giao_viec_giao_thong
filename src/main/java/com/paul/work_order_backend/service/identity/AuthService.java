package com.paul.work_order_backend.service.identity;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.RequestValidation;
import com.paul.work_order_backend.service.device.DeviceService;
import com.paul.work_order_backend.dto.identity.LoginRequest;
import com.paul.work_order_backend.dto.identity.LoginResponse;
import com.paul.work_order_backend.dto.identity.LogoutRequest;
import com.paul.work_order_backend.dto.identity.UserDto;
import com.paul.work_order_backend.entity.AppUser;
import com.paul.work_order_backend.repository.AppUserRepository;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.security.JwtService;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final DeviceService deviceService;

    public AuthService(
            AppUserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            DeviceService deviceService
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.deviceService = deviceService;
    }

    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String normalized = request.username().trim().toLowerCase(Locale.ROOT);
        AppUser user = userRepository.findByUsername(normalized)
                .orElseThrow(() -> ApiException.unauthenticated("Sai tên đăng nhập hoặc mật khẩu."));
        if (!Boolean.TRUE.equals(user.getActive())
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw ApiException.unauthenticated("Sai tên đăng nhập hoặc mật khẩu.");
        }
        JwtService.IssuedToken token = jwtService.issue(user.getId(), user.getRole());
        return new LoginResponse(token.accessToken(), token.expiresAt(), UserDto.from(user, false));
    }

    public void logout(ActorPrincipal actor, LogoutRequest request) {
        if (request.deviceId() == null && request.bindingId() == null) {
            return;
        }
        String deviceId = RequestValidation.trimToNull(request.deviceId());
        String bindingId = RequestValidation.trimToNull(request.bindingId());
        List<String> missing = new ArrayList<>();
        if (deviceId == null) {
            missing.add("deviceId");
        }
        if (bindingId == null) {
            missing.add("bindingId");
        }
        if (!missing.isEmpty()) {
            throw ApiException.validation(missing, "Gửi {} hoặc đủ cả deviceId và bindingId khác rỗng.");
        }
        deviceService.revokeOnLogout(actor.userId(), deviceId, bindingId);
    }
}
