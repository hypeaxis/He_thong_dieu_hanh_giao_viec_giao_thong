package com.paul.work_order_backend.controller;

import com.paul.work_order_backend.common.ApiDocs;
import com.paul.work_order_backend.dto.identity.LoginRequest;
import com.paul.work_order_backend.dto.identity.LoginResponse;
import com.paul.work_order_backend.dto.identity.LogoutRequest;
import com.paul.work_order_backend.security.ActorPrincipal;
import com.paul.work_order_backend.security.ActorResolver;
import com.paul.work_order_backend.service.identity.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@ApiDocs.BadRequest
@ApiDocs.Unauthorized
@ApiDocs.UnprocessableEntity
public class AuthController {

    private final AuthService authService;
    private final ActorResolver actorResolver;

    public AuthController(AuthService authService, ActorResolver actorResolver) {
        this.authService = authService;
        this.actorResolver = actorResolver;
    }

    @PostMapping("/login")
    @ApiResponse(responseCode = "200", description = "Đăng nhập thành công", useReturnTypeSchema = true)
    @Operation(operationId = "login", summary = "A01 · Đăng nhập lấy JWT")
    @SecurityRequirements
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }

    @PostMapping("/logout")
    @ApiResponse(responseCode = "204", description = "Đã xử lý đăng xuất", content = @Content)
    @ApiDocs.ServiceUnavailable
    @Operation(operationId = "logout", summary = "A02 · Đăng xuất và gỡ liên kết thiết bị theo bindingId")
    public ResponseEntity<Void> logout(@Valid @RequestBody LogoutRequest request) {
        ActorPrincipal actor = actorResolver.requireCurrentActor();
        authService.logout(actor, request);
        return ResponseEntity.noContent().build();
    }
}
