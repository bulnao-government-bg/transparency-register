package bg.bulnao.trbg.backoffice;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.adapter.in.security.CertificateSubject;
import bg.bulnao.trbg.m08.adapter.in.security.JwtService;
import bg.bulnao.trbg.m08.adapter.in.web.LoginResponse;
import bg.bulnao.trbg.m08.adapter.out.signature.QtspCertificates;
import bg.bulnao.trbg.m08.application.UserAccountService;
import bg.bulnao.trbg.m08.domain.UserAccount;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.cert.CertPath;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.List;

/**
 * Служебен вход с квалифициран електронен подпис (клиентски TLS сертификат).
 * nginx проверява сертификата и подава {@code X-Client-Cert-Subject} (+ шлюз тайната,
 * пазена от {@code InternalGatewayFilter}). Тук: извличаме ЕГН, търсим
 * {@code UserAccount}, проверяваме вътрешна роля + активност, издаваме кратък (30 мин)
 * JWT — така back-office SPA-то работи без промяна. Виж
 * {@code docs/adr/ADR-0003-auth-planes.md} и {@code docs/backoffice-cert-auth.md}.
 * При {@code trbg.signature.revocation-check=true} тук се проверява и дали сертификатът е отменен (nginx не го
 * прави); SPA-то подновява токена през същия ендпойнт, затова отмяната важи най-късно след 30 мин.
 * Без {@code trbg.internal.gateway-secret} ендпойнтът връща 404.
 */
@RestController
@RequestMapping("/api/v1/auth")
class CertAuthController {

    private static final Logger log = LoggerFactory.getLogger(CertAuthController.class);

    private final UserAccountService userAccountService;
    private final JwtService jwtService;
    private final QtspCertificates qtsp;
    private final boolean behindGateway;

    CertAuthController(UserAccountService userAccountService, JwtService jwtService, QtspCertificates qtsp,
                       @Value("${trbg.internal.gateway-secret:}") String gatewaySecret) {
        this.userAccountService = userAccountService;
        this.jwtService = jwtService;
        this.qtsp = qtsp;
        this.behindGateway = !gatewaySecret.isBlank();
    }

    @PostMapping("/cert")
    LoginResponse cert(@RequestHeader(value = "X-Client-Cert-Subject", required = false) String subjectDn,
                       @RequestHeader(value = "X-Client-Cert-Verify", required = false) String verify,
                       @RequestHeader(value = "X-Client-Cert", required = false) String escapedPem) {
        // Без шлюзова тайна InternalGatewayFilter е спящ и X-Client-Cert-* идват направо от
        // клиента — входът със сертификат съществува само зад nginx.
        if (!behindGateway) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Входът със сертификат не е конфигуриран.");
        }
        if (!"SUCCESS".equalsIgnoreCase(verify)) {
            // Fail-closed: липсващ хедър (nginx не го е задал/изчистил го е на
            // публична/партньорска равнина) се третира еднакво с изричен неуспех,
            // не като "все едно". Виж CVE-подобната находка от код ревюто.
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Клиентският сертификат не е валиден.");
        }
        String nationalId = CertificateSubject.extractNationalId(subjectDn)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED,
                        "Липсва или неразпознат клиентски сертификат."));

        UserAccount account = userAccountService.findByPersonIdentifier(nationalId)
                .orElseThrow(() -> noAccess(nationalId, "няма акаунт"));
        if (!UserAccount.INTERNAL_ROLES.contains(account.role())) {
            throw noAccess(nationalId, "ролята " + account.role() + " не е служебна");
        }
        if (!account.active()) {
            throw noAccess(nationalId, "акаунтът е деактивиран");
        }

        // Последна — мрежова е; само за хора, които иначе биха влезли.
        requireNotRevoked(escapedPem, nationalId);

        String token = jwtService.issueBackOffice(account.id(), account.username(), account.role().name());
        return new LoginResponse(token, account.username(), account.role().name(),
                account.authorityBodyCode(), account.fullName());
    }

    /** {@link DomainException} (400 със съобщение) — SPA-то го показва на страницата за вход. */
    private void requireNotRevoked(String escapedPem, String nationalId) {
        if (!qtsp.revocationCheckEnabled()) {
            return;
        }
        boolean revoked;
        try {
            // $ssl_client_escaped_cert кодира и "+" (%2B), затова URLDecoder не разваля base64-а.
            X509Certificate certificate = (X509Certificate) CertificateFactory.getInstance("X.509").generateCertificate(
                    new ByteArrayInputStream(URLDecoder.decode(escapedPem == null ? "" : escapedPem,
                            StandardCharsets.UTF_8).getBytes(StandardCharsets.US_ASCII)));
            CertPath path = qtsp.pathToTrustedProvider(certificate, List.of());
            if (path == null) {
                throw new DomainException("Издателят на Вашия електронен подпис не е в списъка с доверени доставчици.");
            }
            revoked = qtsp.isRevoked(path);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            log.error("Шлюзът не подаде четим X-Client-Cert — обновете образа му (deploy/nginx/trbg.conf.template).", e);
            throw new DomainException("Сертификатът Ви не може да бъде проверен. Обърнете се към поддръжката.");
        }
        if (revoked) {
            log.warn("Отказан служебен достъп с ОТМЕНЕН сертификат (ЕГН ...{})", tail(nationalId));
            throw new DomainException("Сертификатът на Вашия електронен подпис е отменен. Използвайте валиден КЕП.");
        }
    }

    private static String tail(String nationalId) {
        return nationalId.length() >= 4 ? nationalId.substring(nationalId.length() - 4) : "?";
    }

    /** 403 — back-office SPA-то показва статичната „няма достъп" страница (без redirect към вход). */
    private static ResponseStatusException noAccess(String nationalId, String reason) {
        log.info("Отказан служебен достъп по сертификат (ЕГН ...{}): {}", tail(nationalId), reason);
        return new ResponseStatusException(HttpStatus.FORBIDDEN,
                "Сертификатът е валиден, но нямате служебен достъп до Регистъра за прозрачност.");
    }
}
