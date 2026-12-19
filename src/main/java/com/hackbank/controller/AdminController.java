package com.hackbank.controller;

import com.hackbank.dto.UserResponse;
import com.hackbank.security.AuthenticatedUser;
import com.hackbank.service.AdminService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin", description = "Administrator-only user management API (requires ADMIN role)")
@PreAuthorize("hasRole('ADMIN')")
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/users")
    @Operation(summary = "List all users", description = "Returns all registered users without password hashes.")
    @ApiResponse(responseCode = "200", description = "Users list")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    public ResponseEntity<List<UserResponse>> listUsers() {
        return ResponseEntity.ok(adminService.listUsers());
    }

    @PatchMapping("/users/{userId}/block")
    @Operation(
            summary = "Block a user",
            description = "Blocks the user immediately: existing JWTs are rejected with 403 USER_BLOCKED, login is denied "
                    + "and the user cannot perform operations or receive transfers. Idempotent. An administrator cannot "
                    + "block themselves."
    )
    @ApiResponse(responseCode = "200", description = "User blocked")
    @ApiResponse(responseCode = "400", description = "Attempt to block yourself")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(responseCode = "404", description = "User not found")
    public ResponseEntity<UserResponse> blockUser(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID userId
    ) {
        return ResponseEntity.ok(adminService.setBlocked(admin.id(), userId, true));
    }

    @PatchMapping("/users/{userId}/unblock")
    @Operation(summary = "Unblock a user", description = "Restores login and API access for a blocked user. Idempotent.")
    @ApiResponse(responseCode = "200", description = "User unblocked")
    @ApiResponse(responseCode = "403", description = "ADMIN role required")
    @ApiResponse(responseCode = "404", description = "User not found")
    public ResponseEntity<UserResponse> unblockUser(
            @AuthenticationPrincipal AuthenticatedUser admin,
            @PathVariable UUID userId
    ) {
        return ResponseEntity.ok(adminService.setBlocked(admin.id(), userId, false));
    }
}
