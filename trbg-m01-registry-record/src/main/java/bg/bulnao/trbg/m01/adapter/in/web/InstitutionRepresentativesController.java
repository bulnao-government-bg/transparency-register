package bg.bulnao.trbg.m01.adapter.in.web;

import bg.bulnao.trbg.m01.port.in.FindInstitutionRepresentatives;
import bg.bulnao.trbg.m01.port.in.FindInstitutionRepresentatives.Representative;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * „Представители по моята институция“ (чл. 17, ал. 1, т. 1–2 ЗППИ). Достъпен е само за
 * {@code INSTITUTION_ADMIN} чрез правилото {@code /api/v1/institution/**} в {@code SecurityConfig}.
 * Кодът на органа се взима от сесията, не от заявката, така че чужда институция не може да
 * се поиска.
 */
@RestController
@RequestMapping("/api/v1/institution/representatives")
class InstitutionRepresentativesController {

    private final FindInstitutionRepresentatives representatives;

    InstitutionRepresentativesController(FindInstitutionRepresentatives representatives) {
        this.representatives = representatives;
    }

    @GetMapping
    List<Representative> list() {
        return representatives.list(CurrentActor.currentAuthorityBodyCode());
    }

    @GetMapping(value = "/export.csv", produces = "text/csv")
    ResponseEntity<byte[]> exportCsv() {
        String code = CurrentActor.currentAuthorityBodyCode();
        String csv = representatives.exportCsv(code, CurrentActor.currentAccountId(), CurrentActor.require());
        String fileName = "predstaviteli-" + code + "-"
                + LocalDate.now(ZoneId.of("Europe/Sofia")).format(DateTimeFormatter.BASIC_ISO_DATE) + ".csv";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "text/csv;charset=UTF-8")
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
