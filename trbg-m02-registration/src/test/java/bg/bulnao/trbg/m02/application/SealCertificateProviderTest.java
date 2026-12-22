package bg.bulnao.trbg.m02.application;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.security.cert.X509Certificate;

import static org.assertj.core.api.Assertions.assertThat;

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
    void certificate_subject_identifies_the_institution() {
        SealCertificateProvider provider = new SealCertificateProvider(
                java.nio.file.Path.of(System.getProperty("java.io.tmpdir"), "seal-subject-test.p12").toString(),
                "test-password");

        assertThat(provider.certificate().getSubjectX500Principal().getName()).contains("Сметна палата");
    }
}
