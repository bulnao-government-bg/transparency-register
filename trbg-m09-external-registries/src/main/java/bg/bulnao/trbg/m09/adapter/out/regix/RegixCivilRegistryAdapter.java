package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.CivilRegistryRecord;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.PersonName;
import bg.bulnao.trbg.m09.domain.RegistrySubjectStatus;
import bg.bulnao.trbg.m09.port.out.CivilRegistryPort;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;
import org.w3c.dom.Element;

import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;

/**
 * Реален RegiX адаптер за ЕСГРАОН — {@code GraoNBDAdapter…INBDAPI.ValidPersonSearch}.
 * Активен при {@code trbg.regix.mode} = {@code test}/{@code prod}. Отговорът
 * носи имената + {@code DeathDate} (валиден ⇒ починал).
 */
@Component
@ConditionalOnExpression("!'${trbg.regix.mode:mock}'.equalsIgnoreCase('mock')")
class RegixCivilRegistryAdapter implements CivilRegistryPort {

    static final String OPERATION = "TechnoLogica.RegiX.GraoNBDAdapter.APIService.INBDAPI.ValidPersonSearch";
    private static final String REQUEST_NS = "http://egov.bg/RegiX/GRAO/NBD/ValidPersonRequest";

    private final RegixClient client;
    private final RegixProperties props;

    RegixCivilRegistryAdapter(RegixClient client, RegixProperties props) {
        this.client = client;
        this.props = props;
    }

    @Override
    public Optional<CivilRegistryRecord> lookup(String nationalId, LookupContext context) {
        if (nationalId == null || nationalId.isBlank()) {
            return Optional.empty();
        }
        String argument = "<ValidPersonRequest xmlns=\"" + REQUEST_NS + "\"><EGN>"
                + RegixXml.escape(nationalId) + "</EGN></ValidPersonRequest>";

        return client.execute(OPERATION, argument, RegixCallContext.from(context, props), RegixXml.maskTail(nationalId))
                .flatMap(response -> map(nationalId, response));
    }

    /** {@code ValidPersonResponse} → домейн запис; {@link Optional#empty()} при празен отговор. */
    static Optional<CivilRegistryRecord> map(String nationalId, Element response) {
        String first = RegixXml.text(response, "FirstName");
        String sur = RegixXml.text(response, "SurName");
        String family = RegixXml.text(response, "FamilyName");
        if (first == null && family == null) {
            return Optional.empty();
        }
        LocalDate birth = RegixDates.parse(RegixXml.text(response, "BirthDate"));
        LocalDate death = RegixDates.deathDate(RegixXml.text(response, "DeathDate"), birth);
        RegistrySubjectStatus status = death != null ? RegistrySubjectStatus.DECEASED : RegistrySubjectStatus.ACTIVE;
        return Optional.of(new CivilRegistryRecord(nationalId, new PersonName(first, sur, family),
                birth, death, status, Instant.now()));
    }
}
