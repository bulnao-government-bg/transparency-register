package bg.bulnao.trbg.m08.adapter.out.signature;

import bg.bulnao.trbg.kernel.DomainException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.security.GeneralSecurityException;
import java.security.cert.CertPath;
import java.security.cert.CertPathBuilder;
import java.security.cert.CertPathBuilderException;
import java.security.cert.CertPathValidator;
import java.security.cert.CertPathValidatorException;
import java.security.cert.CertStore;
import java.security.cert.Certificate;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.CollectionCertStoreParameters;
import java.security.cert.PKIXBuilderParameters;
import java.security.cert.PKIXParameters;
import java.security.cert.PKIXRevocationChecker;
import java.security.cert.TrustAnchor;
import java.security.cert.X509CertSelector;
import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Доверените български доставчици на КЕП ({@code deploy/nginx/trusted-qtsp-bundle.pem}) и проверката дали
 * сертификат е отменен. Ползва се за подписите върху декларации ({@link PadesSignatureValidationAdapter}) и за
 * служебния вход с КЕП ({@code CertAuthController} в {@code trbg-app}). Виж {@code docs/backoffice-cert-auth.md} § 2.
 */
@Component
public class QtspCertificates {

    private static final Logger log = LoggerFactory.getLogger(QtspCertificates.class);

    /** Иска изходящ HTTP достъп до доставчиците на КЕП; без отговор се отказва (fail-closed). */
    private final boolean revocationCheck;

    private final Set<TrustAnchor> trustedRoots = new HashSet<>();
    private final List<X509Certificate> trustedIssuingCas = new ArrayList<>();

    public QtspCertificates(@Value("${trbg.signature.revocation-check:false}") boolean revocationCheck,
                            @Value("classpath:qtsp/trusted-qtsp-bundle.pem") Resource trustedBundle) {
        this.revocationCheck = revocationCheck;
        // OCSP с POST: B-Trust, StampIT и InfoNotary отказват GET-а, който JDK-то праща по подразбиране.
        System.setProperty("com.sun.security.ocsp.useget", "false");
        // JDK-то чака по 15 сек. на връзка — подаването държи транзакция, затова 5. Чете ги веднъж, при първа проверка.
        for (String timeout : List.of("ocsp.timeout", "ocsp.readtimeout", "crl.timeout", "crl.readtimeout")) {
            if (System.getProperty("com.sun.security." + timeout) == null) {
                System.setProperty("com.sun.security." + timeout, "5");
            }
        }
        try (InputStream in = trustedBundle.getInputStream()) {
            for (Certificate certificate : CertificateFactory.getInstance("X.509").generateCertificates(in)) {
                X509Certificate ca = (X509Certificate) certificate;
                if (ca.getSubjectX500Principal().equals(ca.getIssuerX500Principal())) {
                    trustedRoots.add(new TrustAnchor(ca, null));
                } else {
                    trustedIssuingCas.add(ca);
                }
            }
        } catch (IOException | CertificateException e) {
            throw new IllegalStateException("Списъкът с доверени доставчици на КЕП не може да се прочете.", e);
        }
        if (trustedRoots.isEmpty()) {
            throw new IllegalStateException("Списъкът с доверени доставчици на КЕП няма нито един root сертификат.");
        }
        if (!revocationCheck) {
            log.warn("trbg.signature.revocation-check=false — отменен КЕП, който е още в срок, СЕ ПРИЕМА "
                    + "(подписи върху декларации и служебен вход).");
        }
    }

    public boolean revocationCheckEnabled() {
        return revocationCheck;
    }

    /**
     * Верига до доверен root (PKIX на JDK-то: подписи, срокове, basicConstraints). {@code embedded} (сертификатите,
     * вградени в подпис) помагат само за междинните звена — доверие носят единствено root-овете от bundle-а.
     *
     * @return {@code null}, ако няма такава верига
     */
    public CertPath pathToTrustedProvider(X509Certificate certificate, Collection<X509Certificate> embedded)
            throws GeneralSecurityException {
        List<X509Certificate> candidates = new ArrayList<>(trustedIssuingCas);
        candidates.addAll(embedded);
        X509CertSelector target = new X509CertSelector();
        target.setCertificate(certificate);
        PKIXBuilderParameters parameters = new PKIXBuilderParameters(trustedRoots, target);
        parameters.addCertStore(CertStore.getInstance("Collection", new CollectionCertStoreParameters(candidates)));
        parameters.setRevocationEnabled(false); // отделно и след това — виж isRevoked
        try {
            return CertPathBuilder.getInstance("PKIX").build(parameters).getCertPath();
        } catch (CertPathBuilderException e) {
            log.warn("Недоверен издател на сертификат за подпис: {}", certificate.getIssuerX500Principal());
            return null;
        }
    }

    /**
     * Проверява цялата верига (без root-а) през OCSP, а при неуспех — през CRL, с вградената проверка на JDK-то.
     * При изключена проверка — винаги {@code false}.
     *
     * @throws DomainException доставчикът не даде отговор — не знаем дали е отменен, затова не приемаме
     */
    public boolean isRevoked(CertPath path) throws GeneralSecurityException {
        if (!revocationCheck) {
            return false;
        }
        CertPathValidator validator = CertPathValidator.getInstance("PKIX");
        PKIXParameters parameters = new PKIXParameters(trustedRoots);
        parameters.addCertPathChecker((PKIXRevocationChecker) validator.getRevocationChecker());
        try {
            validator.validate(path, parameters);
            return false;
        } catch (CertPathValidatorException e) {
            if (e.getReason() == CertPathValidatorException.BasicReason.REVOKED) {
                return true;
            }
            X509Certificate signer = (X509Certificate) path.getCertificates().get(0);
            log.error("Не може да се провери дали КЕП е отменен, издател: {}", signer.getIssuerX500Principal(), e);
            throw new DomainException("В момента доставчикът на електронния подпис не потвърждава дали сертификатът "
                    + "е валиден. Опитайте отново след малко.");
        }
    }
}
