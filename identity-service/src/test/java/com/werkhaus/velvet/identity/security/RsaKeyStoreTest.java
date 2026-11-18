package com.werkhaus.velvet.identity.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.werkhaus.velvet.identity.config.IdentityProperties;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RsaKeyStoreTest {

    @TempDir
    Path dir;

    @Test
    void generatesOnceThenReloadsTheSameKey() {
        var config = new IdentityProperties.Jwt(dir, true, null, null);
        String kid = RsaKeyStore.load(config).signingKey().getKeyID();
        assertThat(Files.exists(dir.resolve("private.pem"))).isTrue();
        assertThat(RsaKeyStore.load(config).signingKey().getKeyID()).isEqualTo(kid);
    }

    @Test
    void productionWithoutKeysFailsFast() {
        var config = new IdentityProperties.Jwt(dir.resolve("missing"), false, null, null);
        assertThatThrownBy(() -> RsaKeyStore.load(config)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("signing key not found");
    }
}
