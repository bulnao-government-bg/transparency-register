package bg.bulnao.trbg.partner;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m04.domain.MeetingNumber;
import bg.bulnao.trbg.m04.port.in.FindMeeting;
import bg.bulnao.trbg.m05.domain.DraftAct;
import bg.bulnao.trbg.m05.port.in.FindDraftActs;
import bg.bulnao.trbg.m05.port.in.LinkMeetingToDraftAct;
import bg.bulnao.trbg.m05.port.in.RegisterDraftAct;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentPartner;
import bg.bulnao.trbg.m08.adapter.in.security.PartnerPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

/**
 * Партньорски API за проекти на актове (чл. 11) — регистриране и обвързване със
 * срещи. Виж {@code docs/partner-api.md}. Партньорът работи само със СОБСТВЕНИТЕ
 * си проекти и срещи (за разлика от служебния {@code DraftActController}, който
 * позволява междуинституционално свързване).
 */
@RestController
@RequestMapping("/api/v1/partner/draft-acts")
class PartnerDraftActController {

    private final RegisterDraftAct registerDraftAct;
    private final LinkMeetingToDraftAct linkMeetingToDraftAct;
    private final FindDraftActs findDraftActs;
    private final FindMeeting findMeeting;
    private final PartnerIdempotency idempotency;

    PartnerDraftActController(RegisterDraftAct registerDraftAct, LinkMeetingToDraftAct linkMeetingToDraftAct,
                              FindDraftActs findDraftActs, FindMeeting findMeeting, PartnerIdempotency idempotency) {
        this.registerDraftAct = registerDraftAct;
        this.linkMeetingToDraftAct = linkMeetingToDraftAct;
        this.findDraftActs = findDraftActs;
        this.findMeeting = findMeeting;
        this.idempotency = idempotency;
    }

    @PostMapping
    ResponseEntity<Object> register(@RequestHeader("Idempotency-Key") String idempotencyKey,
                                     HttpServletRequest httpRequest, @RequestBody RegisterRequest request) {
        PartnerPrincipal partner = CurrentPartner.require();
        return idempotency.apply(idempotencyKey, partner.clientId(), httpRequest, request, request.operatorReference(), () -> {
            RegistryIdentifier id = registerDraftAct.register(request.actType(),
                    Optional.ofNullable(request.identifier()), Optional.ofNullable(request.title()),
                    request.publicationUrl(), partner.authorityBodyCode(), partner.actor(request.operatorReference()));
            return new IdResponse(id.toString());
        });
    }

    @PostMapping("/{id}/link-meeting")
    ResponseEntity<Object> linkMeeting(@PathVariable String id,
                                        @RequestHeader("Idempotency-Key") String idempotencyKey,
                                        HttpServletRequest httpRequest, @RequestBody LinkRequest request) {
        PartnerPrincipal partner = CurrentPartner.require();
        RegistryIdentifier draftActId = requireOwnDraftAct(partner, id);
        requireOwnMeeting(partner, request.meetingNumber());
        return idempotency.apply(idempotencyKey, partner.clientId(), httpRequest, request, request.operatorReference(), () -> {
            linkMeetingToDraftAct.link(draftActId, MeetingNumber.of(request.meetingNumber()),
                    partner.actor(request.operatorReference()));
            return new LinkResult(id, request.meetingNumber());
        });
    }

    private RegistryIdentifier requireOwnDraftAct(PartnerPrincipal partner, String id) {
        DraftAct act = findDraftActs.findById(RegistryIdentifier.of(id))
                .filter(a -> a.registeredByAuthorityBodyCode()
                        .filter(code -> code.equals(partner.authorityBodyCode())).isPresent())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Няма проект на акт с този идентификатор за вашата институция."));
        return act.id();
    }

    private void requireOwnMeeting(PartnerPrincipal partner, String meetingNumber) {
        findMeeting.findByMeetingNumber(MeetingNumber.of(meetingNumber))
                .filter(m -> m.authorityBodyCode().equals(partner.authorityBodyCode()))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Няма среща %s за вашата институция.".formatted(meetingNumber)));
    }

    record RegisterRequest(String actType, String identifier, String title, String publicationUrl,
                            String operatorReference) {
    }

    record LinkRequest(String meetingNumber, String operatorReference) {
    }

    record IdResponse(String id) {
    }

    record LinkResult(String draftActId, String meetingNumber) {
    }
}
