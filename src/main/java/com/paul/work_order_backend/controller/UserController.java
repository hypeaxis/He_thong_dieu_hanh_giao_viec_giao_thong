package com.paul.work_order_backend.controller;

import com.paul.work_order_backend.common.ApiDocs;
import com.paul.work_order_backend.common.PageDto;
import com.paul.work_order_backend.dto.identity.CreateUserRequest;
import com.paul.work_order_backend.dto.identity.UserDto;
import com.paul.work_order_backend.entity.UserRole;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.security.ActorResolver;
import com.paul.work_order_backend.service.identity.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
@ApiDocs.BadRequest
@ApiDocs.Unauthorized
@ApiDocs.Forbidden
public class UserController {

    private final UserService userService;
    private final ActorResolver actorResolver;

    public UserController(UserService userService, ActorResolver actorResolver) {
        this.userService = userService;
        this.actorResolver = actorResolver;
    }

    @GetMapping
    @ApiResponse(responseCode = "200", description = "Danh sách người dùng theo trang", useReturnTypeSchema = true)
    @Operation(operationId = "listUsers", summary = "A03 · Liệt kê tài khoản")
    public PageDto<UserDto> listUsers(
            @Parameter(schema = @Schema(type = "string", allowableValues = {"CD", "FT"}))
            @RequestParam(required = false) UserRole role,
            @RequestParam(required = false) Boolean isActive,
            @ApiDocs.PageNumber @RequestParam(defaultValue = "0") int page,
            @ApiDocs.PageSize @RequestParam(defaultValue = "20") int size
    ) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        return userService.listUsers(actor, role, isActive, page, size);
    }

    @PostMapping
    @ApiResponse(responseCode = "201", description = "Đã tạo tài khoản", useReturnTypeSchema = true)
    @ApiDocs.Conflict
    @ApiDocs.UnprocessableEntity
    @Operation(operationId = "createUser", summary = "A04 · ADMIN tạo tài khoản CD hoặc FT")
    public ResponseEntity<UserDto> createUser(@Valid @RequestBody CreateUserRequest request) {
        UserDto created = userService.createUser(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }
}
