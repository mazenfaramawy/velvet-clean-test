package com.werkhaus.velvet.identity.service;

import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.BusinessRuleException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.identity.domain.Organization;
import com.werkhaus.velvet.identity.domain.StaffStatus;
import com.werkhaus.velvet.identity.domain.StaffUser;
import com.werkhaus.velvet.identity.repository.OrganizationRepository;
import com.werkhaus.velvet.identity.repository.StaffUserRepository;
import com.werkhaus.velvet.identity.security.TokenService;
import com.werkhaus.velvet.identity.security.TokenService.IssuedAccessToken;
import java.time.Clock;
import java.util.UUID;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sign in, refresh, sign out.
 * <p>
 * Order of checks on login matters: the password is verified <i>first</i>, so "pending" or
 * "deactivated" is only revealed to someone who knows the password. Unknown emails still pay the
 * cost of a BCrypt check, so response time doesn't reveal which emails exist.
 */
@Service
public class AuthService {


    private final StaffUserRepository staff;
    private final OrganizationRepository organizations;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;
    private final RefreshTokenService refreshTokens;
    private final Clock clock;
    /** Hash of a random string: unknown emails pay the same BCrypt cost as real ones. */
    private final String timingDummyHash;

    public AuthService(StaffUserRepository staff, OrganizationRepository organizations, PasswordEncoder passwordEncoder,
                       TokenService tokenService, RefreshTokenService refreshTokens, Clock clock) {
        this.staff = staff;
        this.organizations = organizations;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
        this.refreshTokens = refreshTokens;
        this.clock = clock;
        this.timingDummyHash = passwordEncoder.encode(UUID.randomUUID().toString());
    }

    public record Session(StaffUser user, IssuedAccessToken accessToken, String refreshToken) {
    }

    @Transactional(noRollbackFor = ApiException.class)
    public Session login(String rawEmail, String password) {
        StaffUser user = staff.findByEmail(Emails.normalize(rawEmail)).orElse(null);
        if (user == null) {
            passwordEncoder.matches(password, timingDummyHash);
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }
        if (!passwordEncoder.matches(password, user.getPasswordHash())) {
            throw new ApiException(ErrorCode.INVALID_CREDENTIALS);
        }
        assertMayHaveSession(user);
        user.recordLogin(clock.instant());
        RefreshTokenService.Issued refresh = refreshTokens.issueNewFamily(user.getId());
        return new Session(user, tokenService.issueAccessToken(user), refresh.rawToken());
    }

    /** New access token + rotated refresh token. Picks up venue changes made since the last token. */
    @Transactional
    public Session refresh(String rawRefreshToken) {
        RefreshTokenService.Issued next = refreshTokens.rotate(rawRefreshToken);
        StaffUser user = staff.findById(next.token().getUserId())
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_REFRESH_TOKEN));
        assertMayHaveSession(user);
        return new Session(user, tokenService.issueAccessToken(user), next.rawToken());
    }

    public void logout(String rawRefreshToken) {
        refreshTokens.revoke(rawRefreshToken);
    }

    @Transactional(readOnly = true)
    public StaffUser me(UUID userId) {
        return staff.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
    }

    private void assertMayHaveSession(StaffUser user) {
        if (user.getStatus() == StaffStatus.PENDING) {
            throw new BusinessRuleException(ErrorCode.BR_14, "Your account is waiting for an admin to approve it");
        }
        if (user.getStatus() == StaffStatus.DEACTIVATED) {
            throw new ApiException(ErrorCode.ACCOUNT_DEACTIVATED);
        }
        if (user.getOrganizationId() != null) {
            Organization org = organizations.findById(user.getOrganizationId()).orElseThrow();
            if (!org.isActive()) {
                throw new ApiException(ErrorCode.ORGANIZATION_SUSPENDED);
            }
        }
    }
}
