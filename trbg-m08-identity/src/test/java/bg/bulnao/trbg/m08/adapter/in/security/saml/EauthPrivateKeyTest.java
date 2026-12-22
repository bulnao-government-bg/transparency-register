package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.util.io.pem.PemObject;
import org.bouncycastle.util.io.pem.PemWriter;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Path;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Security;
import java.security.interfaces.RSAPrivateKey;

import static org.assertj.core.api.Assertions.assertThat;

class EauthPrivateKeyTest {

    @TempDir
    Path dir;

    /** „PRIVATE KEY“ е PKCS#8 (по подразбиране в OpenSSL 3), „RSA PRIVATE KEY“ — PKCS#1. */
    @ParameterizedTest
    @ValueSource(strings = {"PRIVATE KEY", "RSA PRIVATE KEY"})
    void reads_both_pem_formats(String type) throws Exception {
        Security.addProvider(new BouncyCastleProvider());
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        PrivateKey key = generator.generateKeyPair().getPrivate();
        byte[] der = type.startsWith("RSA")
                ? org.bouncycastle.asn1.pkcs.PrivateKeyInfo.getInstance(key.getEncoded())
                        .parsePrivateKey().toASN1Primitive().getEncoded()
                : key.getEncoded();
        Path file = dir.resolve("sp.key");
        write(file, new PemObject(type, der));

        PrivateKey read = EauthSamlConfig.readPrivateKey(file.toString());

        assertThat(((RSAPrivateKey) read).getModulus()).isEqualTo(((RSAPrivateKey) key).getModulus());
    }

    private static void write(Path file, PemObject object) throws IOException {
        try (PemWriter writer = new PemWriter(new FileWriter(file.toFile()))) {
            writer.writeObject(object);
        }
    }
}
