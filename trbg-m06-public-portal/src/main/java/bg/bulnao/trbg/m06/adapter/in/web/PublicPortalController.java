package bg.bulnao.trbg.m06.adapter.in.web;

import bg.bulnao.trbg.m01.domain.EntryType;
import bg.bulnao.trbg.m01.domain.RegistrationStatus;
import bg.bulnao.trbg.m06.domain.*;
import bg.bulnao.trbg.m06.port.in.IssueCertificate;
import bg.bulnao.trbg.m06.port.in.MeetingSearchCriteria;
import bg.bulnao.trbg.m06.port.in.RegistrySearchCriteria;
import bg.bulnao.trbg.m06.port.in.SearchPublicRegistry;
import bg.bulnao.trbg.m06.port.in.ViewLegislativeFootprint;
import bg.bulnao.trbg.m06.port.in.ViewPublicCalendar;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Публичен REST адаптер за М06 — достъпен за всяко лице, без идентификация
 * (чл. 2, ал. 2 от Наредбата). Всичко върнато оттук вече е преминало през
 * контрола по чл. 20 ЗППИ в application слоя — контролерът не филтрира данни,
 * само сериализира готови публични DTO-та.
 */
@RestController
@RequestMapping("/api/v1/public")
class PublicPortalController {

    private final SearchPublicRegistry searchPublicRegistry;
    private final ViewPublicCalendar viewPublicCalendar;
    private final ViewLegislativeFootprint viewLegislativeFootprint;
    private final IssueCertificate issueCertificate;

    PublicPortalController(SearchPublicRegistry searchPublicRegistry, ViewPublicCalendar viewPublicCalendar,
                            ViewLegislativeFootprint viewLegislativeFootprint, IssueCertificate issueCertificate) {
        this.searchPublicRegistry = searchPublicRegistry;
        this.viewPublicCalendar = viewPublicCalendar;
        this.viewLegislativeFootprint = viewLegislativeFootprint;
        this.issueCertificate = issueCertificate;
    }

    @GetMapping("/registry-entries")
    List<PublicRegistryEntry> search(@RequestParam(required = false) String registrationNumber,
                                      @RequestParam(required = false) String nationalId,
                                      @RequestParam(required = false) String registrationCode,
                                      @RequestParam(required = false) String name,
                                      @RequestParam(required = false) String policyAreaCode,
                                      @RequestParam(required = false) String areaOfInterestCode) {
        if (registrationNumber != null) {
            return searchPublicRegistry.findByRegistrationNumber(registrationNumber).map(List::of).orElse(List.of());
        }
        if (nationalId != null) {
            return searchPublicRegistry.findByNationalId(nationalId).map(List::of).orElse(List.of());
        }
        if (registrationCode != null) {
            return searchPublicRegistry.findByRegistrationCode(registrationCode);
        }
        if (policyAreaCode != null) {
            return searchPublicRegistry.findByPolicyAreaCode(policyAreaCode);
        }
        if (areaOfInterestCode != null) {
            return searchPublicRegistry.findByAreaOfInterestCode(areaOfInterestCode);
        }
        if (name != null) {
            return searchPublicRegistry.searchByName(name);
        }
        return List.of();
    }

    /**
     * Разширено търсене — всички зададени параметри се комбинират с И (чл. 18, ал. 1 ЗППИ).
     * Резултатът е странициран ({@link PagedResult}); {@code page} е 0-базиран, {@code size}
     * по подразбиране 20 (макс. 100). Изрязването е върху пълния филтриран резултат — самото
     * търсене е in-memory (виж {@code PublicPortalService#search}).
     */
    @GetMapping("/registry-entries/search")
    PagedResult<PublicRegistryEntry> advancedSearch(@RequestParam(required = false) String text,
                                                     @RequestParam(required = false) String entryType,
                                                     @RequestParam(required = false) String status,
                                                     @RequestParam(required = false) String policyAreaCode,
                                                     @RequestParam(required = false) String areaOfInterestCode,
                                                     @RequestParam(required = false) String nationalId,
                                                     @RequestParam(required = false) String registrationCode,
                                                     @RequestParam(required = false) String registrationNumber,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        List<PublicRegistryEntry> all = searchPublicRegistry.search(new RegistrySearchCriteria(text,
                parseEnum(EntryType.class, entryType), parseEnum(RegistrationStatus.class, status),
                policyAreaCode, areaOfInterestCode, nationalId, registrationCode, registrationNumber));
        return PagedResult.of(all, page, size);
    }

    /** Невалидна/сгрешена стойност се отхвърля (400), не се третира тихо като "без филтър" —
     * иначе напр. {@code status=REGISTRED} (typo) би върнал резултати за ВСИЧКИ статуси
     * вместо грешка, подвеждащо точно за филтъра, чиято цел е да разграничи
     * REGISTERED/DEREGISTERED (виж код ревюто от 2026-09-05). */
    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, value.trim());
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Невалидна стойност \"" + value + "\" за " + type.getSimpleName());
        }
    }

    @GetMapping("/registry-entries/{registrationNumber}/history")
    List<PublicRegistryHistoryEntry> history(@PathVariable String registrationNumber) {
        return searchPublicRegistry.history(registrationNumber);
    }

    @GetMapping("/registry-entries/{registrationNumber}/meetings")
    List<PublicMeeting> meetingsForEntry(@PathVariable String registrationNumber) {
        return viewPublicCalendar.meetingsForRegistrationNumber(registrationNumber);
    }

    /** Календар на орган с филтри и страници ({@link PagedResult}); {@code linked} = true/false. */
    @GetMapping("/meetings/search")
    PagedResult<PublicMeeting> searchMeetings(@RequestParam String authorityBodyCode,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                              @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                              @RequestParam(required = false) String topic,
                                              @RequestParam(required = false) String representative,
                                              @RequestParam(required = false) Boolean linked,
                                              @RequestParam(required = false) String sort,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        return viewPublicCalendar.searchMeetings(new MeetingSearchCriteria(
                authorityBodyCode, from, to, topic, representative, linked, sort), page, size);
    }

    @GetMapping("/meetings/{meetingNumber}")
    ResponseEntity<PublicMeeting> meetingByNumber(@PathVariable String meetingNumber) {
        return viewPublicCalendar.meetingByNumber(meetingNumber).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/meetings/{meetingNumber}/chain")
    List<PublicMeeting> meetingChain(@PathVariable String meetingNumber) {
        return viewPublicCalendar.meetingChain(meetingNumber);
    }

    @GetMapping("/draft-acts/{draftActId}/footprint")
    ResponseEntity<PublicDraftActFootprint> footprint(@PathVariable String draftActId) {
        return viewLegislativeFootprint.footprint(draftActId).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/certificates/{verificationCode}")
    ResponseEntity<CertificateResponse> verifyCertificate(@PathVariable UUID verificationCode) {
        return issueCertificate.verify(verificationCode).map(CertificateResponse::of).map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    record CertificateResponse(String verificationCode, java.time.Instant issuedAt, PublicRegistryEntry snapshot) {
        static CertificateResponse of(CertificateOfRegistration c) {
            return new CertificateResponse(c.verificationCode().toString(), c.issuedAt(), c.snapshot());
        }
    }
}
