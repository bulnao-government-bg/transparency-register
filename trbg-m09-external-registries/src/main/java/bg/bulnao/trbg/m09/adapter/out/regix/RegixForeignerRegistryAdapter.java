package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.ForeignerRegistryRecord;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.port.out.ForeignerRegistryPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Реален RegiX адаптер за Единния регистър на чужденците —
 * {@code MVRERChAdapter…IMVRERChAPI.GetForeignIdentityV2}. {@code ReturnCode}
 * {@code 0100} = няма данни; валиден {@code DeathDate} ⇒ починал.
 */
@Component
@ConditionalOnExpression("!'${trbg.regix.mode:mock}'.equalsIgnoreCase('mock')")
class RegixForeignerRegistryAdapter implements ForeignerRegistryPort {

    static final String OPERATION = "TechnoLogica.RegiX.MVRERChAdapter.APIService.IMVRERChAPI.GetForeignIdentityV2";
    private static final String REQUEST_NS = "http://egov.bg/RegiX/MVR/RCH/ForeignIdentityInfoRequest";

    private final RegixClient client;
    private final RegixProperties props;

    RegixForeignerRegistryAdapter(RegixClient client, RegixProperties props) {
        this.client = client;
        this.props = props;
    }

    @Override
    public Optional<ForeignerRegistryRecord> lookup(String foreignerId, LookupContext context) {
        if (foreignerId == null || foreignerId.isBlank()) {
            return Optional.empty();
        }
        String argument = "<ForeignIdentityInfoRequest xmlns=\"" + REQUEST_NS + "\">"
                + "<IdentifierType>LNCh</IdentifierType><Identifier>" + RegixXml.escape(foreignerId)
                + "</Identifier></ForeignIdentityInfoRequest>";

        return client.execute(OPERATION, argument, RegixCallContext.from(context, props), RegixXml.maskTail(foreignerId))
                .flatMap(response -> map(foreignerId, response));
    }

    /** {@code ForeignIdentityInfoResponse} → домейн запис. */
    static Optional<ForeignerRegistryRecord> map(String foreignerId, Element response) {
        String returnCode = RegixXml.child(response, "ReturnInformations")
                .map(ri -> RegixXml.text(ri, "ReturnCode")).orElse(null);
        if ("0100".equals(returnCode)) {
            return Optional.empty();
        }
        PersonName name = RegixXml.child(response, "PersonNames")
                .map(n -> new PersonName(RegixXml.text(n, "FirstName"), RegixXml.text(n, "Surname"),
                        RegixXml.text(n, "FamilyName")))
                .orElse(PersonName.empty());
        if (!name.isPresent()) {
            return Optional.empty();
        }
        LocalDate birth = RegixDates.parse(RegixXml.text(response, "BirthDate"));
        LocalDate death = RegixDates.deathDate(RegixXml.text(response, "DeathDate"), birth);
        String nationality = RegixXml.descendant(response, "NationalityCode").map(RegixXml::text).orElse(null);
        return Optional.of(new ForeignerRegistryRecord(foreignerId, name, birth, death, nationality,
                death != null ? RegistrySubjectStatus.DECEASED : RegistrySubjectStatus.ACTIVE, Instant.now()));
    }
}
