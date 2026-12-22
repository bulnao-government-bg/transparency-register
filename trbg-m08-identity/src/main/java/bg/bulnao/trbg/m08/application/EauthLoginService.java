package bg.bulnao.trbg.m08.application;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.RegistrationStatus;
import bg.bulnao.trbg.m08.domain.UserAccount;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Проверката след успешна eAuth идентификация, обща за двата входни пътя — мок JSON
 * ({@code AuthController#eauthLogin}) и реален SAML2 браузърен redirect
 * ({@code EauthSamlAuthenticationSuccessHandler}). Лицето вече е доказало самоличността си
 * пред идентификационното средство; тук само сверяваме дали има регистриран, активен акаунт
 * и дали ролята му е позволена през тази врата (виж {@code SecurityConfig.INTERNAL_ROLES}).
 */
@Service
public class EauthLoginService {

    private final UserAccountService userAccountService;
    /** true (реален деплой зад nginx с КЕП) → вътрешните роли НЕ влизат през eAuth (нито мок, нито
     * SAML), само с клиентски сертификат — виж ADR-0003 и {@code CertAuthController}. */
    private final boolean backOfficeCertOnly;

    public EauthLoginService(UserAccountService userAccountService,
                              @Value("${trbg.backoffice.cert-only:false}") boolean backOfficeCertOnly) {
        this.userAccountService = userAccountService;
        this.backOfficeCertOnly = backOfficeCertOnly;
    }

    /**
     * След проверена самоличност: трябва ли лицето да се регистрира (няма акаунт, или предишната му заявка е
     * отказана — може да кандидатства пак, виж {@code UserAccountService#reusingDeactivatedRow}). Чакащ
     * одобрение, деактивиран или активен акаунт НЕ е „нужна регистрация" — {@link #authenticate} дава
     * подходящото съобщение/вход.
     */
    public boolean needsSignup(String personIdentifier) {
        return userAccountService.findByPersonIdentifier(personIdentifier)
                .map(account -> account.registrationStatus() == RegistrationStatus.REJECTED)
                .orElse(true);
    }

    public UserAccount authenticate(String personIdentifier) {
        UserAccount account = userAccountService.findByPersonIdentifier(personIdentifier)
                .orElseThrow(() -> new DomainException(
                        "Няма регистриран потребител с този идентификатор. Регистрирайте се."));
        if (!account.active()) {
            throw new DomainException(account.registrationStatus() == RegistrationStatus.PENDING_APPROVAL
                    ? "Заявката все още чака одобрение от Администратора на Сметната палата."
                    : "Потребителят е деактивиран.");
        }
        if (backOfficeCertOnly && UserAccount.INTERNAL_ROLES.contains(account.role())) {
            throw new DomainException("Служебният достъп е само с квалифициран електронен подпис (КЕП), не през eAuth.");
        }
        return account;
    }
}
