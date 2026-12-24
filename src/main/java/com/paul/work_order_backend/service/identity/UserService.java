package com.paul.work_order_backend.service.identity;

import com.paul.work_order_backend.common.ApiException;
import com.paul.work_order_backend.common.ErrorCode;
import com.paul.work_order_backend.common.PageDto;
import com.paul.work_order_backend.common.RequestValidation;
import com.paul.work_order_backend.dto.identity.CreateUserRequest;
import com.paul.work_order_backend.dto.identity.UserDto;
import com.paul.work_order_backend.entity.AppUser;
import com.paul.work_order_backend.entity.UserRole;
import com.paul.work_order_backend.repository.AppUserRepository;
import com.paul.work_order_backend.security.ActorPrincipal;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {

    private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9._-]{3,64}$");

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(AppUserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public PageDto<UserDto> listUsers(ActorPrincipal actor, UserRole roleFilter, Boolean isActive, int page, int size) {
        RequestValidation.validatePageAndSize(page, size);

        if (actor.role() == UserRole.CD) {
            if (roleFilter != null && roleFilter != UserRole.FT) {
                throw ApiException.forbidden("CD chỉ được xem danh sách FT đang hoạt động.");
            }
            if (Boolean.FALSE.equals(isActive)) {
                throw ApiException.forbidden("CD chỉ được xem danh sách FT đang hoạt động.");
            }
            Page<AppUser> result = userRepository.searchUsers(
                    UserRole.FT, Boolean.TRUE, List.of(UserRole.FT), RequestValidation.pageRequest(page, size));
            List<UserDto> items = result.getContent().stream()
                    .map(u -> UserDto.from(u, true))
                    .toList();
            return new PageDto<>(items, page, size, result.getTotalElements());
        }

        if (actor.role() == UserRole.ADMIN) {
            if (roleFilter == UserRole.ADMIN) {
                throw ApiException.badRequest("Chỉ hỗ trợ lọc role CD hoặc FT.");
            }
            Page<AppUser> result = userRepository.searchUsers(
                    roleFilter, isActive, List.of(UserRole.CD, UserRole.FT), RequestValidation.pageRequest(page, size));
            List<UserDto> items = result.getContent().stream()
                    .map(u -> UserDto.from(u, false))
                    .toList();
            return new PageDto<>(items, page, size, result.getTotalElements());
        }

        throw ApiException.forbidden("Không có quyền truy cập danh sách người dùng.");
    }

    @Transactional
    public UserDto createUser(CreateUserRequest request) {
        if (request.role() == UserRole.ADMIN) {
            throw ApiException.validation("role", "Không được phép tạo tài khoản ADMIN qua API này.");
        }
        String normalizedUsername = request.username().trim().toLowerCase(Locale.ROOT);
        if (!USERNAME_PATTERN.matcher(normalizedUsername).matches()) {
            throw ApiException.validation("username",
                    "Tên đăng nhập phải từ 3 đến 64 ký tự gồm chữ thường, chữ số, chấm, gạch ngang hoặc gạch dưới.");
        }
        String fullName = RequestValidation.trimToNull(request.fullName());
        if (fullName == null || fullName.length() > 160) {
            throw ApiException.validation("fullName", "Họ tên phải từ 1 đến 160 ký tự.");
        }
        String phone = RequestValidation.trimToNull(request.phone());
        if (phone != null && phone.length() > 32) {
            throw ApiException.validation("phone", "Số điện thoại tối đa 32 ký tự.");
        }
        if (userRepository.existsByUsername(normalizedUsername)) {
            throw ApiException.conflict(ErrorCode.USERNAME_TAKEN, "Tên đăng nhập đã tồn tại.");
        }

        AppUser user = new AppUser();
        user.setUsername(normalizedUsername);
        user.setFullName(fullName);
        user.setPhone(phone);
        user.setRole(request.role());
        user.setActive(Boolean.TRUE);
        user.setPasswordHash(passwordEncoder.encode(request.password()));

        try {
            AppUser saved = userRepository.saveAndFlush(user);
            return UserDto.from(saved, false);
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict(ErrorCode.USERNAME_TAKEN, "Tên đăng nhập đã tồn tại.");
        }
    }
}
