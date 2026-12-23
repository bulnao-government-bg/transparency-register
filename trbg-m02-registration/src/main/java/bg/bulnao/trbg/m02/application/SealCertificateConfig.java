package bg.bulnao.trbg.m02.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.security.cert.X509Certificate;

@Configuration
class SealCertificateConfig {

    private static final Logger log = LoggerFactory.getLogger(SealCertificateConfig.class);

    @Bean
    SealCertificateProvider sealCertificateProvider(
            @Value("${trbg.seal.keystore-path:}") String keystorePath,
            @Value("${trbg.seal.keystore-password:}") String keystorePassword) {
        if (!keystorePath.isBlank() && !new File(keystorePath).exists()) {
            // Без това сгрешен път би генерирал самоподписан печат, без никой да разбере.
            throw new IllegalStateException("TRBG_SEAL_KEYSTORE_PATH сочи към липсващ файл: " + keystorePath);
        }
        SealCertificateProvider provider = keystorePath.isBlank()
                ? new SealCertificateProvider("./data/seal.p12", "trbg-dev-seal")
                : new SealCertificateProvider(keystorePath, keystorePassword);
        X509Certificate certificate = provider.certificate();
        if (certificate.getSubjectX500Principal().equals(certificate.getIssuerX500Principal())) {
            log.error("Електронният печат е САМОПОДПИСАН — декларациите и удостоверенията ще се показват като "
                    + "недоверени. За продукция задайте TRBG_SEAL_KEYSTORE_PATH и TRBG_SEAL_KEYSTORE_PASSWORD.");
        }
        requireUsable(provider);
        return provider;
    }

    /** Пробен подпис при старта: печат с неподходящ ключ (напр. EC) иначе проваля чак първата декларация. */
    private static void requireUsable(SealCertificateProvider provider) {
        try (PDDocument probe = new PDDocument()) {
            probe.addPage(new PDPage());
            ByteArrayOutputStream pdf = new ByteArrayOutputStream();
            probe.save(pdf);
            new DeclarationPdfSigner(provider).seal(pdf.toByteArray());
        } catch (IOException | RuntimeException e) {
            throw new IllegalStateException("С електронния печат не може да се подписва — нужен е RSA ключ "
                    + "(ключът е " + provider.privateKey().getAlgorithm() + ").", e);
        }
    }
}
