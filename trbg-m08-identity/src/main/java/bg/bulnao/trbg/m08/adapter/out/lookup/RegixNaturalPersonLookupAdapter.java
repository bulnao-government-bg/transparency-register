package bg.bulnao.trbg.m08.adapter.out.lookup;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.BgNationalIdentifiers;
import bg.bulnao.trbg.m08.domain.NaturalPersonLookup;
import bg.bulnao.trbg.m08.port.out.NaturalPersonLookupPort;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * Имената при регистрация идват от ГРАО (ЕГН) / регистъра на чужденците (ЛНЧ) през RegiX — през същия
 * {@link LookupRegistrySubject}, който ползват М01/М02 (журнализира се там, при {@code trbg.regix.mode=mock}
 * връща заглушка на М09). Активен при {@code trbg.eauth.mode=saml}.
 *
 * <p>Още няма потребител ({@code operatorReference=null}) и няма партида; справката се журнализира на
 * общия „преди-регистрация" агрегат на М09, с актьор {@link Actor.AutomatedSystem}.
 */
@Component
@ConditionalOnProperty(name = "trbg.eauth.mode", havingValue = "saml")
public class RegixNaturalPersonLookupAdapter implements NaturalPersonLookupPort {

    private static final Actor ACTOR = new Actor.AutomatedSystem("eauth-signup");
    private static final String SERVICE_REFERENCE = "eauth-signup";

    private final LookupRegistrySubject lookupRegistrySubject;

    public RegixNaturalPersonLookupAdapter(LookupRegistrySubject lookupRegistrySubject) {
        this.lookupRegistrySubject = lookupRegistrySubject;
    }

    @Override
    public NaturalPersonLookup lookup(String personIdentifier) {
        String identifierType = BgNationalIdentifiers.typeIdCodeOf(personIdentifier);
        if (identifierType == null) {
            return NaturalPersonLookup.unavailable();
        }
        LookupContext context = LookupContext.registration(null, SERVICE_REFERENCE, null);
        return lookupRegistrySubject.lookupNaturalPerson(personIdentifier, identifierType, context, ACTOR)
                .map(person -> {
                    if (person.terminal()) {
                        return NaturalPersonLookup.deceased();
                    }
                    String fullName = person.name().fullName();
                    return fullName.isBlank() ? NaturalPersonLookup.unavailable() : NaturalPersonLookup.found(fullName);
                })
                .orElseGet(NaturalPersonLookup::unavailable);
    }
}
