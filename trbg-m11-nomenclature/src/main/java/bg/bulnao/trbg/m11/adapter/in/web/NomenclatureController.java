package bg.bulnao.trbg.m11.adapter.in.web;

import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

/**
 * Публично четене на контролираните речници (М11) — захранва dropdown/select
 * контролите на двата фронтенда (напр. вида идентификатор, сферите на
 * дейност, областите на интерес при вписване — М01/М02). Съзнателно
 * публично (не изисква вход): самите кодови списъци не са данни по чл. 20
 * ЗППИ, а UI-то за вписване трябва да ги зареди преди/по време на входа.
 */
@RestController
@RequestMapping("/api/v1/nomenclatures")
class NomenclatureController {

    private final ReadNomenclature readNomenclature;

    NomenclatureController(ReadNomenclature readNomenclature) {
        this.readNomenclature = readNomenclature;
    }

    @GetMapping("/{type}")
    List<NomenclatureValueResponse> byType(@PathVariable String type,
                                            @RequestParam(required = false) LocalDate date) {
        NomenclatureType nomenclatureType = parseType(type);
        LocalDate effectiveDate = date != null ? date : LocalDate.now(ZoneId.of("Europe/Sofia"));
        return readNomenclature.activeOn(nomenclatureType, effectiveDate).stream()
                .map(NomenclatureController::toResponse)
                .toList();
    }

    private static NomenclatureType parseType(String raw) {
        return NomenclatureType.fromPathSegment(raw)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Непозната номенклатура: " + raw));
    }

    private static NomenclatureValueResponse toResponse(NomenclatureValue v) {
        return new NomenclatureValueResponse(v.code(), v.name());
    }

    record NomenclatureValueResponse(String code, String name) {
    }
}
