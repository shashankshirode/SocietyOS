package com.societyos.auth.api;

import com.societyos.auth.application.AuthService;
import com.societyos.shared.api.ApiConstants;
import com.societyos.shared.api.ApiResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/auth")
@Tag(name = "Authentication & Identity", description = "OTP login, JWT issuance, session refresh, and multi-home context switching")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping({"/otp/request", "/otp/resend"})
    @Operation(summary = "Request or resend login OTP challenge")
    public ResponseEntity<ApiResponse<Map<String, Object>>> requestOtp(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.requestOtp(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/otp/verify")
    @Operation(summary = "Verify OTP challenge and issue JWT session")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyOtp(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.verifyOtpFromPayload(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/register", "/residents/register", "/resident-invitations/accept"})
    @Operation(summary = "Register a new person/user or accept a society resident invitation")
    public ResponseEntity<ApiResponse<Map<String, Object>>> register(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.registerUser(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate with mobile and verified OTP")
    public ResponseEntity<ApiResponse<Map<String, Object>>> login(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.verifyOtpFromPayload(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/refresh", "/refresh-token"})
    @Operation(summary = "Rotate refresh token and obtain fresh JWT")
    public ResponseEntity<ApiResponse<Map<String, Object>>> refresh(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.refreshFromPayload(body), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/me")
    @Operation(summary = "Return verified active identity and tenant context")
    public ResponseEntity<ApiResponse<Map<String, Object>>> me(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.getCurrentIdentity(), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/switch-context")
    @Operation(summary = "Switch active society, unit, or role within verified memberships")
    public ResponseEntity<ApiResponse<Map<String, Object>>> switchContext(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.switchContextFromPayload(body), ApiConstants.extractTraceId(request)));
    }

    @PostMapping("/logout")
    @Operation(summary = "Revoke current session refresh token")
    public ResponseEntity<ApiResponse<Map<String, Object>>> logout(
            @RequestBody(required = false) Map<String, Object> body, HttpServletRequest request) {
        authService.logoutFromPayload(body, false);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("loggedOut", true), ApiConstants.extractTraceId(request)));
    }

    @PostMapping({"/logout-all", "/logout-all-devices"})
    @Operation(summary = "Revoke all active sessions for current user")
    public ResponseEntity<ApiResponse<Map<String, Object>>> logoutAll(HttpServletRequest request) {
        authService.logout(null, true);
        return ResponseEntity.ok(ApiResponse.ok(Map.of("loggedOutAll", true), ApiConstants.extractTraceId(request)));
    }

    @GetMapping("/personas")
    @Operation(summary = "List seeded local development personas (local profile only)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> personas(HttpServletRequest request) {
        return ResponseEntity.ok(ApiResponse.ok(authService.listSeedPersonas(), ApiConstants.extractTraceId(request)));
    }
}
