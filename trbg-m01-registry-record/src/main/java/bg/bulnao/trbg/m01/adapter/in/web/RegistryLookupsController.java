package bg.bulnao.trbg.m01.adapter.in.web;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.m01.port.out.ParliamentBillLookupPort;
import bg.bulnao.trbg.m01.port.out.PublicConsultationLookupPort;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m09.domain.LookupContext;
import bg.bulnao.trbg.m09.domain.Manager;
import bg.bulnao.trbg.m09.port.in.LookupRegistrySubject;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;

/**
 * Помощни справки за autofill във формата за вписване (RegistryRecordController) —
 * НЕ променят регистъра, само подпомагат попълването:
 *
 * <ol>
 *   <li>{@code /commercial-register} — ЮЛ по ЕИК през RegiX (М09
 *       {@link LookupRegistrySubject}): наименование, правна форма, представители,
 *       начин на управление/представляване. В {@code trbg.regix.mode=mock} —
 *       фиктивни, но структурно верни данни.</li>
 *   <li>{@code /natural-person} — ФЛ по ЕГН (ГРАО) / ЛНЧ (регистър на чужденци):
 *       имена + флаг „починал".</li>
 *   <li>{@code /public-consultations} — реален HTTP lookup към strategy.bg.</li>
 *   <li>{@code /parliament-bill} — реален HTTP lookup към parliament.bg.</li>
 * </ol>
 *
 * <p>Всяка RegiX справка се журнализира през М12 (чл. 12, ал. 2 ЗППИ).
 */
@RestController
@RequestMapping("/api/v1/registry-lookups")
class RegistryLookupsController {

    /** Справките по ЕГН/ЛНЧ връщат имената на лицето — без лимит един акаунт би могъл да ги изброява.
     * Достатъчно за формуляр с много представители. */
    private final HourlyLimit naturalPersonLookups = new HourlyLimit(30);
    /** Справката по ЕИК връща имена и ЕГН/ЛНЧ на представляващите (нужни са за декларацията) — същият лимит. */
    private final HourlyLimit legalEntityLookups = new HourlyLimit(30);
    private final LookupRegistrySubject lookupRegistrySubject;
    private final PublicConsultationLookupPort publicConsultationLookupPort;
    private final ParliamentBillLookupPort parliamentBillLookupPort;

    RegistryLookupsController(LookupRegistrySubject lookupRegistrySubject,
                               PublicConsultationLookupPort publicConsultationLookupPort,
                               ParliamentBillLookupPort parliamentBillLookupPort) {
        this.lookupRegistrySubject = lookupRegistrySubject;
        this.publicConsultationLookupPort = publicConsultationLookupPort;
        this.parliamentBillLookupPort = parliamentBillLookupPort;
    }

    @GetMapping("/commercial-register")
    ResponseEntity<CommercialRegisterLookupResponse> lookupCommercialRegister(@RequestParam String eik) {
        Actor.Person actor = CurrentActor.require();
        if (!legalEntityLookups.tryAcquire(CurrentActor.currentAccountId(), Instant.now())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        LookupContext ctx = LookupContext.registration(null, "eik:" + eik, operator());
        return lookupRegistrySubject.lookupLegalEntity(eik, ctx, actor)
                .map(RegistryLookupsController::toResponse)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.ok(CommercialRegisterLookupResponse.notFound()));
    }

    /** POST, за да не попада ЕГН/ЛНЧ в адреса (логове на шлюза, история). */
    @PostMapping("/natural-person")
    ResponseEntity<NaturalPersonLookupResponse> lookupNaturalPerson(@RequestBody NaturalPersonLookupRequest request) {
        String identifier = request.identifier();
        String identifierType = request.identifierType();
        Actor.Person actor = CurrentActor.require();
        if (!naturalPersonLookups.tryAcquire(CurrentActor.currentAccountId(), Instant.now())) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).build();
        }
        LookupContext ctx = LookupContext.registration(null, "id:" + identifierType, operator());
        return lookupRegistrySubject.lookupNaturalPerson(identifier, identifierType, ctx, actor)
                .map(p -> new NaturalPersonLookupResponse(true,
                        p.name().given(), p.name().middle(), p.name().family(), p.terminal()))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.ok(NaturalPersonLookupResponse.notFound()));
    }

    @GetMapping("/public-consultations")
    ResponseEntity<PublicConsultationLookupResponse> lookupPublicConsultation(@RequestParam String number) {
        return publicConsultationLookupPort.lookup(number)
                .map(info -> ResponseEntity.ok(new PublicConsultationLookupResponse(true, info.title(), info.link())))
                .orElseGet(() -> ResponseEntity.ok(PublicConsultationLookupResponse.notFound()));
    }

    @GetMapping("/parliament-bill")
    ResponseEntity<ParliamentBillLookupResponse> lookupParliamentBill(@RequestParam String signature) {
        return parliamentBillLookupPort.lookup(signature)
                .map(info -> ResponseEntity.ok(new ParliamentBillLookupResponse(true, info.title(), info.link())))
                .orElseGet(() -> ResponseEntity.ok(ParliamentBillLookupResponse.notFound()));
    }

    private static String operator() {
        try {
            return CurrentActor.currentAccountId().toString();
        } catch (RuntimeException e) {
            return null;
        }
    }

    private static CommercialRegisterLookupResponse toResponse(LookupRegistrySubject.LegalEntity e) {
        List<RepresentativeView> reps = e.representatives().stream()
                .map(m -> new RepresentativeView(m.identifier(), m.identifierType(),
                        m.name() == null ? null : m.name().fullName()))
                .toList();
        return new CommercialRegisterLookupResponse(true, e.name(), "Агенция по вписванията",
                e.legalFormAbbr(), e.legalFormName(), e.wayOfManagement(), e.wayOfRepresentation(),
                e.status().name(), e.terminal(),
                e.representatives().stream().filter(Manager::isNationalId).map(Manager::identifier).toList(),
                reps, e.liquidationOrInsolvency());
    }

    record CommercialRegisterLookupResponse(boolean found, String companyName, String registeringAuthorityName,
                                             String legalFormAbbr, String legalFormName, String wayOfManagement,
                                             String wayOfRepresentation, String status, boolean terminal,
                                             List<String> representativeNationalIds, List<RepresentativeView> representatives,
                                             String liquidationOrInsolvency) {
        static CommercialRegisterLookupResponse notFound() {
            return new CommercialRegisterLookupResponse(false, null, null, null, null, null, null, null, false,
                    List.of(), List.of(), null);
        }
    }

    record RepresentativeView(String identifier, String identifierType, String fullName) {
    }

    record NaturalPersonLookupRequest(String identifier, String identifierType) {
    }

    record NaturalPersonLookupResponse(boolean found, String givenName, String middleName, String familyName,
                                        boolean terminal) {
        static NaturalPersonLookupResponse notFound() {
            return new NaturalPersonLookupResponse(false, null, null, null, false);
        }
    }

    record PublicConsultationLookupResponse(boolean found, String title, String link) {
        static PublicConsultationLookupResponse notFound() {
            return new PublicConsultationLookupResponse(false, null, null);
        }
    }

    record ParliamentBillLookupResponse(boolean found, String title, String link) {
        static ParliamentBillLookupResponse notFound() {
            return new ParliamentBillLookupResponse(false, null, null);
        }
    }
}
