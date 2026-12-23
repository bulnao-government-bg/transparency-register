package bg.bulnao.trbg.m06.application;

import bg.bulnao.trbg.kernel.DomainException;
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.cert.X509v3CertificateBuilder;
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter;
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.operator.ContentSigner;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.math.BigInteger;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.Security;
import java.security.cert.X509Certificate;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

/**
 * Временен self-signed сертификат за институционалния електронен печат — огледално на
 * {@code trbg-m02-registration}'s {@code SealCertificateProvider} (същия модел за декларацията,
 * виж docs/superpowers/specs/2026-08-21-declaration-signing-verification-design.md, §2); не е
 * споделен клас между модулите (установена конвенция), но сочи към СЪЩИЯ keystore път по
 * подразбиране ({@code trbg.seal.keystore-path}), така че двата модула зареждат един и същ
 * institutional keypair/сертификат — едно и също "печатче", не две различни.
 *
 * <p>Ще бъде заменен с реалното Квалифицирано удостоверение за усъвършенстван електронен
 * печат, когато бъде закупено — засега само self-signed, без верига до trusted list.
 */
class SealCertificateProvider {

    static {
        Security.addProvider(new BouncyCastleProvider());
    }

    private static final String ALIAS = "trbg-seal";

    private final PrivateKey privateKey;
    private final X509Certificate certificate;

    SealCertificateProvider(String keystorePath, String keystorePassword) {
        try {
            File file = new File(keystorePath);
            KeyStore keyStore = KeyStore.getInstance("PKCS12");
            if (file.exists()) {
                try (FileInputStream in = new FileInputStream(file)) {
                    keyStore.load(in, keystorePassword.toCharArray());
                }
                // В издаден от доставчик .p12 името на ключа е друго — взима се единственият ключ.
                String alias = ALIAS;
                if (!keyStore.isKeyEntry(alias)) {
                    List<String> keys = new ArrayList<>();
                    for (String a : Collections.list(keyStore.aliases())) {
                        if (keyStore.isKeyEntry(a)) {
                            keys.add(a);
                        }
                    }
                    if (keys.size() != 1) {
                        throw new IllegalStateException("очаква се точно един ключ в " + keystorePath
                                + ", а има " + keys.size());
                    }
                    alias = keys.get(0);
                }
                this.privateKey = (PrivateKey) keyStore.getKey(alias, keystorePassword.toCharArray());
                this.certificate = (X509Certificate) keyStore.getCertificate(alias);
            } else {
                KeyPair keyPair = generateKeyPair();
                X509Certificate generatedCert = generateCertificate(keyPair);
                keyStore.load(null, null);
                keyStore.setKeyEntry(ALIAS, keyPair.getPrivate(), keystorePassword.toCharArray(),
                        new X509Certificate[]{generatedCert});
                if (file.getParentFile() != null) {
                    file.getParentFile().mkdirs();
                }
                try (FileOutputStream out = new FileOutputStream(file)) {
                    keyStore.store(out, keystorePassword.toCharArray());
                }
                this.privateKey = keyPair.getPrivate();
                this.certificate = generatedCert;
            }
        } catch (Exception e) {
            throw new DomainException("Неуспешно зареждане/генериране на сертификат за печата: " + e.getMessage(), e);
        }
    }

    PrivateKey privateKey() {
        return privateKey;
    }

    X509Certificate certificate() {
        return certificate;
    }

    private static KeyPair generateKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA", "BC");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static X509Certificate generateCertificate(KeyPair keyPair) throws Exception {
        X500Name subject = new X500Name("CN=Сметна палата на Република България, O=Сметна палата, C=BG");
        BigInteger serial = BigInteger.valueOf(Instant.now().toEpochMilli());
        Date notBefore = Date.from(Instant.now());
        Date notAfter = Date.from(Instant.now().plus(3650, ChronoUnit.DAYS));

        X509v3CertificateBuilder builder = new JcaX509v3CertificateBuilder(
                subject, serial, notBefore, notAfter, subject, keyPair.getPublic());
        ContentSigner signer = new JcaContentSignerBuilder("SHA256withRSA")
                .setProvider("BC").build(keyPair.getPrivate());
        return new JcaX509CertificateConverter().setProvider("BC").getCertificate(builder.build(signer));
    }
}
