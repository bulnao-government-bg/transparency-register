package bg.bulnao.trbg.m02.application;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.cert.X509Certificate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SealCertificateProviderTest {

    @Test
    void generates_new_keypair_and_certificate_when_file_does_not_exist(@TempDir Path tempDir) {
        Path keystorePath = tempDir.resolve("seal.p12");
        SealCertificateProvider provider = new SealCertificateProvider(keystorePath.toString(), "test-password");

        assertThat(provider.privateKey()).isNotNull();
        assertThat(provider.certificate()).isNotNull();
        assertThat(keystorePath).exists();
    }

    @Test
    void reuses_existing_keypair_across_instances(@TempDir Path tempDir) {
        Path keystorePath = tempDir.resolve("seal.p12");
        SealCertificateProvider first = new SealCertificateProvider(keystorePath.toString(), "test-password");
        X509Certificate firstCert = first.certificate();

        SealCertificateProvider second = new SealCertificateProvider(keystorePath.toString(), "test-password");

        assertThat(second.certificate()).isEqualTo(firstCert);
    }

    @Test
    void a_configured_keystore_must_exist_and_may_use_any_key_alias(@TempDir Path tempDir) throws Exception {
        SealCertificateConfig config = new SealCertificateConfig();
        Path missing = tempDir.resolve("missing.p12");
        assertThatThrownBy(() -> config.sealCertificateProvider(missing.toString(), "p"))
                .hasMessageContaining("missing.p12");
        assertThat(missing).doesNotExist();

        SealCertificateProvider source = new SealCertificateProvider(tempDir.resolve("a.p12").toString(), "p");
        KeyStore issued = KeyStore.getInstance("PKCS12");
        issued.load(null, null);
        issued.setKeyEntry("name given by the issuer", source.privateKey(), "p".toCharArray(),
                new X509Certificate[]{source.certificate()});
        Path file = tempDir.resolve("issued.p12");
        try (var out = Files.newOutputStream(file)) {
            issued.store(out, "p".toCharArray());
        }
        assertThat(config.sealCertificateProvider(file.toString(), "p").certificate()).isEqualTo(source.certificate());
    }

    @Test
    void certificate_subject_identifies_the_institution() {
        SealCertificateProvider provider = new SealCertificateProvider(
                java.nio.file.Path.of(System.getProperty("java.io.tmpdir"), "seal-subject-test.p12").toString(),
                "test-password");

        assertThat(provider.certificate().getSubjectX500Principal().getName()).contains("Сметна палата");
    }
}
