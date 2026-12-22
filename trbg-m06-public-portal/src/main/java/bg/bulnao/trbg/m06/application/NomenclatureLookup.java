package bg.bulnao.trbg.m06.application;

import bg.bulnao.trbg.m11.domain.NomenclatureType;
import bg.bulnao.trbg.m11.domain.NomenclatureValue;
import bg.bulnao.trbg.m11.port.in.ReadNomenclature;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Резолвира номенклатурни кодове (POLICYAREAS/AREAOFINTEREST) до описанията им за
 * удостоверението (PDF) — не се показват сурови кодове там. Огледално на
 * {@code trbg-m02-registration}'s {@code NomenclatureLookup} (същият модел за декларацията);
 * не е споделен клас между модулите — всеки application слой пази собствено копие на този
 * малък helper, вместо нова кръстосана зависимост само за него.
 */
final class NomenclatureLookup {

    private final ReadNomenclature readNomenclature;
    private final Map<NomenclatureType, Map<String, String>> cache = new EnumMap<>(NomenclatureType.class);

    NomenclatureLookup(ReadNomenclature readNomenclature) {
        this.readNomenclature = readNomenclature;
    }

    String describeAll(NomenclatureType type, List<String> codes) {
        return codes.stream().map(code -> describe(type, code)).collect(Collectors.joining(", "));
    }

    private String describe(NomenclatureType type, String code) {
        return byCode(type).getOrDefault(code, code);
    }

    private Map<String, String> byCode(NomenclatureType type) {
        return cache.computeIfAbsent(type, t -> readNomenclature.activeOn(t, LocalDate.now(ZoneId.of("Europe/Sofia"))).stream()
                .collect(Collectors.toMap(NomenclatureValue::code, NomenclatureValue::name, (a, b) -> a)));
    }
}
