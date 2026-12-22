package bg.bulnao.trbg.m08.adapter.in.security;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.DomainException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;
import java.util.UUID;

/**
 * Достъп до текущия автентикиран извършител (за журнала) от Spring Security
 * контекста — заменя hardcoded {@code devActor()} заглушките в контролерите
 * на другите модули, след включването на {@code JwtAuthenticationFilter}
 * (виж SecurityConfig в trbg-app).
 */
public final class CurrentActor {

    private CurrentActor() {
    }

    /** @throws DomainException ако няма автентикирана сесия (не би трябвало да се стигне тук зад SecurityFilterChain) */
    public static Actor.Person require() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof TrbgUserDetails userDetails)) {
            throw new DomainException("Няма автентикирана сесия за текущото действие.");
        }
        return userDetails.actor();
    }

    /**
     * UUID на текущия акаунт (М08 {@code UserAccount.id}) — за self-service заявки,
     * които трябва да филтрират/проверяват собственост върху партида (М01), за разлика
     * от {@link #require()}, който носи само {@code username}+{@code role} (за журнала).
     *
     * @throws DomainException ако няма автентикирана сесия
     */
    public static UUID currentAccountId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof TrbgUserDetails userDetails)) {
            throw new DomainException("Няма автентикирана сесия за текущото действие.");
        }
        return userDetails.accountId();
    }

    /**
     * ЕГН/ЛНЧ на текущия логнат потребител — за self-service заявки, които трябва да
     * сравнят самоличност срещу партида (М01 {@code RegistryRecord#isAccessibleBy}),
     * различно от {@link #currentAccountId()} (акаунтът, който е подал вписването, може да
     * е различен от лицето, чиято самоличност съвпада с партидата).
     *
     * @throws DomainException ако няма автентикирана сесия
     */
    public static String currentPersonIdentifier() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof TrbgUserDetails userDetails)) {
            throw new DomainException("Няма автентикирана сесия за текущото действие.");
        }
        return userDetails.personIdentifier();
    }

    /**
     * Институцията по чл. 5 на текущо автентикирания подател — от JWT сесията, НЕ от клиента
     * (за self-service ендпойнти, скоупнати институционално: {@code InstitutionUserController},
     * {@code PartnerApiClientController}, {@code MeetingController}, {@code DraftActController} —
     * бяха дублирали идентична логика на 4 места, виж код ревюто от 2026-09-05).
     *
     * @throws DomainException ако няма сесия или текущият потребител няма зададена институция
     */
    public static String currentAuthorityBodyCode() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof TrbgUserDetails userDetails)
                || userDetails.authorityBodyCode() == null) {
            throw new DomainException("Текущият потребител няма зададена институция по чл. 5.");
        }
        return userDetails.authorityBodyCode();
    }

    /** Като {@link #currentAuthorityBodyCode()}, но празно (без изключение) за потребител без институция. */
    public static Optional<String> authorityBodyCodeIfAny() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication != null && authentication.getPrincipal() instanceof TrbgUserDetails userDetails
                ? Optional.ofNullable(userDetails.authorityBodyCode()) : Optional.empty();
    }

    /** Потребителското име (ЕГН/ЛНЧ) на текущата сесия — виж {@link TrbgUserDetails#getUsername()}. */
    public static String currentUsername() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || !(authentication.getPrincipal() instanceof TrbgUserDetails userDetails)) {
            throw new DomainException("Няма автентикирана сесия за текущото действие.");
        }
        return userDetails.getUsername();
    }
}
