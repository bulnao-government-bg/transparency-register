package bg.bulnao.trbg.m06.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.File;

/** Класът и bean методът са кръстени различно от {@code trbg-m02-registration}'s едноименната
 * конфигурация (същите два модула съжителстват в един Spring context, сглобен от
 * {@code trbg-app}) — Spring дава bean име по подразбиране и на самия {@code @Configuration}
 * клас (= простото му име), затова две еднакво кръстени config класа в различни пакети се
 * сблъскват при component-scan, дори методите им да имат различни имена. */
@Configuration
class CertificateSealConfig {

    @Bean
    SealCertificateProvider certificateSealCertificateProvider(
            @Value("${trbg.seal.keystore-path:}") String keystorePath,
            @Value("${trbg.seal.keystore-password:}") String keystorePassword) {
        if (keystorePath.isBlank()) {
            return new SealCertificateProvider("./data/seal.p12", "trbg-dev-seal");
        }
        if (!new File(keystorePath).exists()) {
            // Проверката е и в М02: който bean се създаде пръв, не бива да генерира печат на сгрешен път.
            throw new IllegalStateException("TRBG_SEAL_KEYSTORE_PATH сочи към липсващ файл: " + keystorePath);
        }
        return new SealCertificateProvider(keystorePath, keystorePassword);
    }
}
