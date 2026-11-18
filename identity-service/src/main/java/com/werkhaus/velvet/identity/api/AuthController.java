package com.werkhaus.velvet.identity.api;

import com.werkhaus.velvet.common.security.CurrentUser;
import com.werkhaus.velvet.identity.api.dto.AuthDtos.LoginRequest;
import com.werkhaus.velvet.identity.api.dto.AuthDtos.MeResponse;
import com.werkhaus.velvet.identity.api.dto.AuthDtos.SignupRequest;
import com.werkhaus.velvet.identity.api.dto.AuthDtos.SignupResponse;
import com.werkhaus.velvet.identity.api.dto.AuthDtos.TokenResponse;
import com.werkhaus.velvet.identity.config.IdentityProperties;
import com.werkhaus.velvet.identity.domain.StaffUser;
import com.werkhaus.velvet.identity.service.AuthService;
import com.werkhaus.velvet.identity.service.SignupService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.Duration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Sign-in for staff. The access token is returned in the body (kept in memory by the app); the
 * refresh token only ever travels in an httpOnly cookie scoped to /api/auth.
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "Auth")
public class AuthController {

    private final AuthService auth;
    private final SignupService signup;
    private final CurrentUser currentUser;
    private final IdentityProperties props;

    public AuthController(AuthService auth, SignupService signup, CurrentUser currentUser, IdentityProperties props) {
        this.auth = auth;
        this.signup = signup;
        this.currentUser = currentUser;
        this.props = props;
    }

    @PostMapping("/login")
    @Operation(summary = "Sign in with email and password",
            description = "401 INVALID_CREDENTIALS · 403 BR-14 (pending approval) · 403 ACCOUNT_DEACTIVATED")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest body) {
        return withSession(auth.login(body.email(), body.password()));
    }

    @PostMapping("/refresh")
    @Operation(summary = "Exchange the refresh cookie for a new access token (rotates the cookie)")
    public ResponseEntity<TokenResponse> refresh(@CookieValue(name = "${velvet.identity.cookie.name:velvet_refresh}",
            required = false) String refreshToken) {
        return withSession(auth.refresh(refreshToken));
    }

    @PostMapping("/logout")
    @Operation(summary = "End this session (revokes the refresh token, clears the cookie)")
    public ResponseEntity<Void> logout(@CookieValue(name = "${velvet.identity.cookie.name:velvet_refresh}",
            required = false) String refreshToken) {
        auth.logout(refreshToken);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO).toString()).build();
    }

    @PostMapping("/signup")
    @Operation(summary = "Agent sign-up with an organization invite code (account starts PENDING)")
    public ResponseEntity<SignupResponse> signup(@Valid @RequestBody SignupRequest body) {
        StaffUser user = signup.signUp(body.inviteCode(), body.fullName(), body.email(), body.password(), body.phone()).value();
        return ResponseEntity.status(HttpStatus.CREATED).body(new SignupResponse(user.getId(), user.getStatus(),
                "Thanks! An admin will review your request. You can sign in once it is approved."));
    }

    @GetMapping("/me")
    @Operation(summary = "The signed-in staff member")
    public MeResponse me() {
        return MeResponse.of(auth.me(currentUser.principal().userId()));
    }

    private ResponseEntity<TokenResponse> withSession(AuthService.Session session) {
        TokenResponse body = new TokenResponse(session.accessToken().value(), "Bearer",
                session.accessToken().expiresInSeconds(), session.accessToken().expiresAt(), MeResponse.of(session.user()));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), props.jwt().refreshTokenTtl()).toString())
                .body(body);
    }

    private ResponseCookie cookie(String value, Duration maxAge) {
        return ResponseCookie.from(props.cookie().name(), value)
                .httpOnly(true)
                .secure(props.cookie().secure())
                .sameSite(props.cookie().sameSite())
                .path("/api/auth")
                .maxAge(maxAge)
                .build();
    }
}
