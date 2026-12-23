package bg.bulnao.trbg.m02.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;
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
        return provider;
    }
}
