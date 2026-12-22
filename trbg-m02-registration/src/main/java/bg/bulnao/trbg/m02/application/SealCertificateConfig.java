package bg.bulnao.trbg.m02.application;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
class SealCertificateConfig {

    @Bean
    SealCertificateProvider sealCertificateProvider(
            @Value("${trbg.seal.keystore-path:./data/seal.p12}") String keystorePath,
            @Value("${trbg.seal.keystore-password:trbg-dev-seal}") String keystorePassword) {
        return new SealCertificateProvider(keystorePath, keystorePassword);
    }
}
