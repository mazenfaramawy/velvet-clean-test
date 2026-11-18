package com.werkhaus.velvet.identity.security;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;
import com.werkhaus.velvet.identity.config.IdentityProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The RS256 signing key. Loaded from {@code keyDir} (mounted secret / volume). In local
 * development ({@code generateIfMissing}) a 3072-bit pair is created on first start and kept in
 * the volume so tokens survive restarts. Production must provide the files; startup fails otherwise.
 */
public final class RsaKeyStore {

    private static final Logger log = LoggerFactory.getLogger(RsaKeyStore.class);
    private static final String PRIVATE = "private.pem";
    private static final String PUBLIC = "public.pem";

    private final RSAKey signingKey;

    private RsaKeyStore(RSAKey signingKey) {
        this.signingKey = signingKey;
    }

    public static RsaKeyStore load(IdentityProperties.Jwt config) {
        Path dir = config.keyDir();
        Path privatePath = dir.resolve(PRIVATE);
        Path publicPath = dir.resolve(PUBLIC);
        try {
            if (!Files.exists(privatePath) || !Files.exists(publicPath)) {
                if (!config.generateIfMissing()) {
                    throw new IllegalStateException("JWT signing key not found in " + dir
                            + " (expected " + PRIVATE + " and " + PUBLIC + ")");
                }
                log.warn("No JWT signing key in {}: generating a new local-development key pair", dir);
                generate(dir, privatePath, publicPath);
            }
            KeyFactory rsa = KeyFactory.getInstance("RSA");
            RSAPrivateKey privateKey = (RSAPrivateKey) rsa.generatePrivate(new PKCS8EncodedKeySpec(readPem(privatePath)));
            RSAPublicKey publicKey = (RSAPublicKey) rsa.generatePublic(new X509EncodedKeySpec(readPem(publicPath)));
            RSAKey key = new RSAKey.Builder(publicKey).privateKey(privateKey).keyUse(KeyUse.SIGNATURE)
                    .keyIDFromThumbprint().build();
            log.info("JWT signing key loaded (kid={})", key.getKeyID());
            return new RsaKeyStore(key);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (GeneralSecurityException | JOSEException e) {
            throw new IllegalStateException("Invalid JWT signing key in " + dir, e);
        }
    }

    /** Test helper: an in-memory key. */
    public static RsaKeyStore of(RSAKey key) {
        return new RsaKeyStore(key);
    }

    public RSAKey signingKey() {
        return signingKey;
    }

    public RSAPublicKey publicKey() {
        try {
            return signingKey.toRSAPublicKey();
        } catch (JOSEException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void generate(Path dir, Path privatePath, Path publicPath) throws IOException, GeneralSecurityException {
        Files.createDirectories(dir);
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(3072);
        KeyPair pair = generator.generateKeyPair();
        writePem(privatePath, "PRIVATE KEY", pair.getPrivate().getEncoded());
        writePem(publicPath, "PUBLIC KEY", pair.getPublic().getEncoded());
        try {
            Files.setPosixFilePermissions(privatePath, PosixFilePermissions.fromString("rw-------"));
        } catch (UnsupportedOperationException ignored) {
            // non-POSIX file system (e.g. Windows dev box)
        }
    }

    private static void writePem(Path path, String type, byte[] der) throws IOException {
        String body = Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII)).encodeToString(der);
        Files.writeString(path, "-----BEGIN " + type + "-----\n" + body + "\n-----END " + type + "-----\n");
    }

    private static byte[] readPem(Path path) throws IOException {
        String pem = Files.readString(path)
                .replaceAll("-----(BEGIN|END) [A-Z ]+-----", "")
                .replaceAll("\\s", "");
        return Base64.getDecoder().decode(pem);
    }
}
