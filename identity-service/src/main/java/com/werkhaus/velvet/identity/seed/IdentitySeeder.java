package com.werkhaus.velvet.identity.seed;

import com.werkhaus.velvet.common.demo.DemoIds;
import com.werkhaus.velvet.identity.config.IdentityProperties;
import com.werkhaus.velvet.identity.domain.InviteCode;
import com.werkhaus.velvet.identity.domain.Organization;
import com.werkhaus.velvet.identity.domain.StaffUser;
import com.werkhaus.velvet.identity.repository.InviteCodeRepository;
import com.werkhaus.velvet.identity.repository.OrganizationRepository;
import com.werkhaus.velvet.identity.repository.StaffUserRepository;
import java.time.Clock;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent start-up seed.
 * <ul>
 *   <li>SUPER_ADMIN: created whenever {@code velvet.identity.seed.super-admin-email/password} are set
 *       (that is how a fresh production install gets its first operator). Never self-registered.</li>
 *   <li>Demo organization + staff: only when {@code velvet.identity.seed.demo=true}.</li>
 * </ul>
 */
@Component
public class IdentitySeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(IdentitySeeder.class);

    public static final String DEMO_SLUG = "demo-hospitality";
    /** Typed by people as "DEMO-JOIN-26"; dashes and case are ignored. */
    public static final String DEMO_INVITE = "DEMOJOIN26";

    private final IdentityProperties props;
    private final OrganizationRepository organizations;
    private final StaffUserRepository staff;
    private final InviteCodeRepository invites;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;

    public IdentitySeeder(IdentityProperties props, OrganizationRepository organizations, StaffUserRepository staff,
                          InviteCodeRepository invites, PasswordEncoder passwordEncoder, Clock clock) {
        this.props = props;
        this.organizations = organizations;
        this.staff = staff;
        this.invites = invites;
        this.passwordEncoder = passwordEncoder;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seedSuperAdmin();
        if (props.seed().demo()) {
            seedDemo();
        }
    }

    private void seedSuperAdmin() {
        String email = props.seed().superAdminEmail();
        String password = props.seed().superAdminPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return;
        }
        if (staff.existsByEmail(email.toLowerCase())) {
            return;
        }
        staff.save(StaffUser.superAdmin(email.toLowerCase(), passwordEncoder.encode(password), "Werkhaus Operator")
                .withFixedId(DemoIds.SUPER_ADMIN));
        log.info("Seeded SUPER_ADMIN {}", email);
    }

    private void seedDemo() {
        if (organizations.existsById(DemoIds.ORGANIZATION)) {
            return;
        }
        String password = props.seed().demoPassword();
        if (password == null || password.isBlank()) {
            log.warn("velvet.identity.seed.demo=true but no demo-password set: demo seed skipped");
            return;
        }
        String hash = passwordEncoder.encode(password);

        organizations.save(Organization.withId(DemoIds.ORGANIZATION, "Demo Hospitality Group", DEMO_SLUG, "Africa/Cairo"));

        staff.save(StaffUser.admin(DemoIds.ORGANIZATION, "admin@demo.velvet.test", hash, "Mariam Adel", "+201001234567")
                .withFixedId(DemoIds.ADMIN));

        StaffUser nour = StaffUser.pendingAgent(DemoIds.ORGANIZATION, "nour@demo.velvet.test", hash, "Nour Hassan", "+201112223334")
                .withFixedId(DemoIds.AGENT_NOUR);
        nour.assignVenues(Set.of(DemoIds.VENUE_LUNE, DemoIds.VENUE_CEDAR));
        nour.approve(DemoIds.ADMIN, clock.instant());
        staff.save(nour);

        StaffUser karim = StaffUser.pendingAgent(DemoIds.ORGANIZATION, "karim@demo.velvet.test", hash, "Karim Fathy", "+201223334445")
                .withFixedId(DemoIds.AGENT_KARIM);
        karim.assignVenues(Set.of(DemoIds.VENUE_CEDAR));
        karim.approve(DemoIds.ADMIN, clock.instant());
        staff.save(karim);

        // Left PENDING on purpose, to try the approval flow (and BR-14 on login).
        staff.save(StaffUser.pendingAgent(DemoIds.ORGANIZATION, "youssef@demo.velvet.test", hash, "Youssef Samir", "+201005556667")
                .withFixedId(DemoIds.AGENT_PENDING));

        invites.save(new InviteCode(DemoIds.ORGANIZATION, DEMO_INVITE, "Demo invite", null, null, DemoIds.ADMIN));
        log.info("Seeded demo organization '{}' with 1 admin, 2 agents, 1 pending agent", DEMO_SLUG);
    }
}
