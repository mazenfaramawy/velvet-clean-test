package com.werkhaus.velvet.identity.config;

import java.nio.file.Path;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code velvet.identity.*} */
@ConfigurationProperties("velvet.identity")
public record IdentityProperties(Jwt jwt, Cookie cookie, Seed seed, Lockout lockout,
                                 java.util.Map<String, String> serviceClients) {

    public IdentityProperties {
        // client id -> secret, for service-to-service tokens (blank secrets are ignored)
        serviceClients = serviceClients == null ? java.util.Map.of() : java.util.Map.copyOf(serviceClients);
        lockout = lockout == null ? new Lockout(10, Duration.ofMinutes(15)) : lockout;
        jwt = jwt == null ? new Jwt(null, false, null, null) : jwt;
        cookie = cookie == null ? new Cookie(null, true, null) : cookie;
        seed = seed == null ? new Seed(false, null, null, null) : seed;
    }

    /**
     * @param keyDir             folder holding {@code private.pem} (PKCS#8) and {@code public.pem}
     * @param generateIfMissing  local development only: create a key pair on first start
     */
    public record Jwt(Path keyDir, boolean generateIfMissing, Duration accessTokenTtl, Duration refreshTokenTtl) {
        public Jwt {
            keyDir = keyDir == null ? Path.of("/keys") : keyDir;
            accessTokenTtl = accessTokenTtl == null ? Duration.ofMinutes(15) : accessTokenTtl;
            refreshTokenTtl = refreshTokenTtl == null ? Duration.ofDays(14) : refreshTokenTtl;
        }
    }

    /** The refresh-token cookie. {@code secure=false} only for plain-HTTP localhost. */
    public record Cookie(String name, boolean secure, String sameSite) {
        public Cookie {
            name = name == null ? "velvet_refresh" : name;
            sameSite = sameSite == null ? "Lax" : sameSite;
        }
    }

    /** Per-account brute-force protection (on top of the gateway's per-IP limit). */
    public record Lockout(int maxAttempts, Duration duration) {
        public Lockout {
            maxAttempts = maxAttempts <= 0 ? 10 : maxAttempts;
            duration = duration == null ? Duration.ofMinutes(15) : duration;
        }
    }

    /** Demo data (organization, staff) and the SUPER_ADMIN account. */
    public record Seed(boolean demo, String superAdminEmail, String superAdminPassword, String demoPassword) {
    }
}
