package bg.bulnao.trbg.m11.adapter.in.web;

import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m08.adapter.in.security.CurrentActor;
import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;
import bg.bulnao.trbg.m11.port.in.AddNomenclatureValue;
import bg.bulnao.trbg.m11.port.in.ManageNomenclature;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.List;

/**
 * Административно CRUD за номенклатурите (чл. 5, ал. 4 от Наредбата; чл. 11,
 * ал. 6 НОИИСРЕАУ) — само за системния {@code ADMINISTRATOR}, само през
 * back-office (виж {@code SecurityConfig}: {@code /api/v1/admin/**} изисква
 * {@code ROLE_ADMINISTRATOR}). Различно от публичното {@code /api/v1/nomenclatures/{type}}
 * (виж {@code NomenclatureController}) — тук се вижда пълната история
 * (вкл. деактивирани стойности) и се редактира; там само активните към дата.
 */
@RestController
@RequestMapping("/api/v1/admin/nomenclatures")
class NomenclatureAdminController {

    private final AddNomenclatureValue addNomenclatureValue;
    private final ManageNomenclature manageNomenclature;

    NomenclatureAdminController(AddNomenclatureValue addNomenclatureValue, ManageNomenclature manageNomenclature) {
        this.addNomenclatureValue = addNomenclatureValue;
        this.manageNomenclature = manageNomenclature;
    }

    /** Списък на поддържаните видове номенклатури — за падащото меню на back-office формата. */
    @GetMapping("/types")
    List<String> types() {
        return Arrays.stream(NomenclatureType.values()).map(Enum::name).toList();
    }

    @GetMapping("/{type}")
    List<NomenclatureValueResponse> listAll(@PathVariable String type) {
        return manageNomenclature.listAll(parseType(type)).stream()
                .map(NomenclatureAdminController::toResponse).toList();
    }

    @PostMapping("/{type}")
    NomenclatureValueResponse add(@PathVariable String type, @Valid @RequestBody AddValueRequest request) {
        LocalDate validFrom = request.validFrom() != null ? request.validFrom() : LocalDate.now(ZoneId.of("Europe/Sofia"));
        NomenclatureValue value = addNomenclatureValue.add(
                parseType(type), request.code(), request.name(), validFrom, CurrentActor.require());
        return toResponse(value);
    }

    @PostMapping("/{type}/{id}/deactivate")
    NomenclatureValueResponse deactivate(@PathVariable String type, @PathVariable String id,
                                          @RequestBody DeactivateRequest request) {
        LocalDate validUntil = request.validUntil() != null ? request.validUntil() : LocalDate.now(ZoneId.of("Europe/Sofia"));
        NomenclatureValue value = manageNomenclature.deactivate(
                RegistryIdentifier.of(id), validUntil, CurrentActor.require());
        return toResponse(value);
    }

    @PostMapping("/{type}/{id}/sort-order")
    NomenclatureValueResponse reorder(@PathVariable String type, @PathVariable String id,
                                       @RequestBody ReorderRequest request) {
        NomenclatureValue value = manageNomenclature.reorder(
                RegistryIdentifier.of(id), request.sortOrder(), CurrentActor.require());
        return toResponse(value);
    }

    private static NomenclatureType parseType(String raw) {
        return NomenclatureType.fromPathSegment(raw)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Непозната номенклатура: " + raw));
    }

    private static NomenclatureValueResponse toResponse(NomenclatureValue v) {
        return new NomenclatureValueResponse(v.id().toString(), v.type().name(), v.code(), v.name(),
                v.validFrom(), v.validUntil().orElse(null), v.sortOrder());
    }

    record AddValueRequest(@NotBlank String code, @NotBlank String name, LocalDate validFrom) {
    }

    record DeactivateRequest(LocalDate validUntil) {
    }

    record ReorderRequest(int sortOrder) {
    }

    record NomenclatureValueResponse(String id, String type, String code, String name,
                                      LocalDate validFrom, LocalDate validUntil, int sortOrder) {
    }
}

