package com.werkhaus.velvet.identity.service;

import com.werkhaus.velvet.common.audit.AuditActor;
import com.werkhaus.velvet.common.audit.Audited;
import com.werkhaus.velvet.common.audit.AuditedResult;
import com.werkhaus.velvet.common.error.ApiException;
import com.werkhaus.velvet.common.error.ErrorCode;
import com.werkhaus.velvet.identity.domain.InviteCode;
import com.werkhaus.velvet.identity.domain.Organization;
import com.werkhaus.velvet.identity.domain.StaffUser;
import com.werkhaus.velvet.identity.repository.InviteCodeRepository;
import com.werkhaus.velvet.identity.repository.OrganizationRepository;
import com.werkhaus.velvet.identity.repository.StaffUserRepository;
import java.time.Clock;
import java.util.Map;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Agent self sign-up: valid invite code → PENDING account in that organization.
 * The account cannot sign in (BR-14) until an ADMIN approves it and assigns venues.
 */
@Service
public class SignupService {

    private final InviteCodeRepository codes;
    private final OrganizationRepository organizations;
    private final StaffUserRepository staff;
    private final PasswordEncoder passwordEncoder;
    private final AuditActor actor;
    private final Clock clock;

    public SignupService(InviteCodeRepository codes, OrganizationRepository organizations, StaffUserRepository staff,
                         PasswordEncoder passwordEncoder, AuditActor actor, Clock clock) {
        this.codes = codes;
        this.organizations = organizations;
        this.staff = staff;
        this.passwordEncoder = passwordEncoder;
        this.actor = actor;
        this.clock = clock;
    }

    @Audited
    @Transactional
    public AuditedResult<StaffUser> signUp(String rawCode, String fullName, String rawEmail, String password, String phone) {
        InviteCode invite = codes.findByCode(InviteCode.normalize(rawCode))
                .filter(c -> c.isUsableAt(clock.instant()))
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_INVITE_CODE));
        Organization org = organizations.findById(invite.getOrganizationId())
                .filter(Organization::isActive)
                .orElseThrow(() -> new ApiException(ErrorCode.INVALID_INVITE_CODE));

        String email = Emails.normalize(rawEmail);
        if (staff.existsByEmail(email)) {
            throw new ApiException(ErrorCode.CONFLICT, "Email is already registered", Map.of("email", "is already registered"));
        }
        if (codes.consumeOne(invite.getId(), clock.instant()) == 0) {
            // lost a race for the last use, or it expired in between
            throw new ApiException(ErrorCode.INVALID_INVITE_CODE);
        }
        StaffUser user = staff.save(StaffUser.pendingAgent(org.getId(), email, passwordEncoder.encode(password),
                fullName.trim(), phone));
        return AuditedResult.of(user, actor.event(org.getId(), "StaffUser", user.getId(), null, "PENDING",
                "signed up with invite " + InviteCode.display(invite.getCode())));
    }
}
