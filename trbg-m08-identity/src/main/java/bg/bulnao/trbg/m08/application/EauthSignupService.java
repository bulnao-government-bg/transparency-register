package bg.bulnao.trbg.m08.application;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.kernel.PayloadJson;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m08.domain.NaturalPersonLookup;
import bg.bulnao.trbg.m08.domain.UserAccount;
import bg.bulnao.trbg.m08.domain.VerifiedIdentity;
import bg.bulnao.trbg.m08.domain.event.UserAccountRegistered;
import bg.bulnao.trbg.m08.port.in.RegisterUserAccount;
import bg.bulnao.trbg.m08.port.out.NaturalPersonLookupPort;
import bg.bulnao.trbg.m12.port.in.AppendJournalEntry;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Регистрация на потребител след еАвт: самоличността е доказана от еАвт ({@link VerifiedIdentity}), имената
 * идват от ГРАО/МВР през RegiX ({@link NaturalPersonLookupPort}); при недостъпен регистър — резервно от
 * еАвт {@code personName} (проверено от доставчика на идентичност). Лице, вписано като починало, не може да
 * се регистрира. Откъде са имената се записва в журнала ({@link UserAccountRegistered}).
 */
@Service
public class EauthSignupService {

    /** CLIENT — dev mock входът, където имената идват от клиента. */
    public enum NameSource { REGIX, EAUTH, CLIENT }

    public record ResolvedName(String fullName, NameSource source) {
    }

    private final NaturalPersonLookupPort naturalPersonLookup;
    private final RegisterUserAccount registerUserAccount;
    private final AppendJournalEntry journal;

    public EauthSignupService(NaturalPersonLookupPort naturalPersonLookup, RegisterUserAccount registerUserAccount,
                               AppendJournalEntry journal) {
        this.naturalPersonLookup = naturalPersonLookup;
        this.registerUserAccount = registerUserAccount;
        this.journal = journal;
    }

    public ResolvedName resolveName(VerifiedIdentity identity) {
        NaturalPersonLookup lookup = naturalPersonLookup.lookup(identity.personIdentifier());
        return switch (lookup.status()) {
            case DECEASED -> throw new DomainException("Лицето е вписано като починало — регистрация не е възможна.");
            case FOUND -> new ResolvedName(lookup.fullName(), NameSource.REGIX);
            case UNAVAILABLE -> {
                if (identity.eauthName() == null || identity.eauthName().isBlank()) {
                    throw new DomainException("Не могат да се установят имената Ви. Опитайте по-късно.");
                }
                yield new ResolvedName(identity.eauthName(), NameSource.EAUTH);
            }
        };
    }

    public UserAccount signUpInterestRepresentative(VerifiedIdentity identity, ResolvedName name) {
        UserAccount account = registerUserAccount.signUpInterestRepresentative(identity.personIdentifier(), name.fullName());
        journalRegistered(account, name);
        return account;
    }

    public UserAccount signUpInstitutionAdmin(VerifiedIdentity identity, ResolvedName name, String authorityBodyCode,
                                               byte[] authorizationOrderDocument, String email) {
        UserAccount account = registerUserAccount.signUpInstitutionAdmin(identity.personIdentifier(), name.fullName(),
                authorityBodyCode, authorizationOrderDocument, email);
        journalRegistered(account, name);
        return account;
    }

    /** Без лични данни в payload-а — само ролята, статусът и източникът на имената. */
    private void journalRegistered(UserAccount account, ResolvedName name) {
        journal.append(new UserAccountRegistered(UUID.randomUUID(), RegistryIdentifier.of(account.id()),
                        Instant.now(), account.asActor()),
                PayloadJson.serialize(new RegisteredPayload(account.role().name(),
                        account.registrationStatus().name(), name.source().name())));
    }

    private record RegisteredPayload(String role, String registrationStatus, String nameSource) {
    }
}
