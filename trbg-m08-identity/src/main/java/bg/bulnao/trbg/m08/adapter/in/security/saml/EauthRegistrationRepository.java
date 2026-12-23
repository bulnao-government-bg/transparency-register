package bg.bulnao.trbg.m08.adapter.in.security.saml;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistration;
import org.springframework.security.saml2.provider.service.registration.RelyingPartyRegistrationRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.function.Supplier;

/**
 * Регистрацията "eauth" по метадатата на еАвт. Недостъпна еАвт не спира приложението (публичният регистър и
 * входът с КЕП не зависят от нея): опитва се отново всяка минута, а дотогава входът през еАвт отказва
 * (виж {@link EauthUnavailableController}). Заредената метадата се обновява през {@link #REFRESH}, за да се
 * приеме нов сертификат на еАвт без рестарт; при неуспех остава последната добра.
 */
class EauthRegistrationRepository implements RelyingPartyRegistrationRepository {

    private static final Logger log = LoggerFactory.getLogger(EauthRegistrationRepository.class);
    static final Duration REFRESH = Duration.ofHours(6);

    private final Supplier<RelyingPartyRegistration> loader;
    private volatile RelyingPartyRegistration current;
    private volatile Instant loadedAt = Instant.EPOCH;

    EauthRegistrationRepository(Supplier<RelyingPartyRegistration> loader) {
        this.loader = loader;
        refresh(Instant.now());
    }

    @Scheduled(initialDelay = 60_000, fixedDelay = 60_000)
    void refresh() {
        refresh(Instant.now());
    }

    void refresh(Instant now) {
        if (loadedAt.plus(REFRESH).isAfter(now)) {
            return;
        }
        try {
            current = loader.get();
            loadedAt = now;
            log.info("Метадатата на еАвт е заредена.");
        } catch (RuntimeException e) {
            log.error("Метадатата на еАвт не може да се зареди — {}: {}", current == null
                    ? "входът през еАвт НЕ работи" : "ползва се последната заредена", e.toString());
        }
    }

    @Override
    public RelyingPartyRegistration findByRegistrationId(String registrationId) {
        RelyingPartyRegistration registration = current;
        return registration != null && registration.getRegistrationId().equals(registrationId) ? registration : null;
    }
}
