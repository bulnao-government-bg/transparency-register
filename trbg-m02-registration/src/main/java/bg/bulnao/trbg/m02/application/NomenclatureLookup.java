package bg.bulnao.trbg.m02.application;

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
 * Резолвира номенклатурни кодове (М11 — TYPEID/POLICYAREAS/AREAOFINTEREST/ACTTYPE) до
 * описанията им, за да не се показват сурови кодове никъде в декларацията (изрично
 * изискване). Кешира по вид номенклатура за целия рендер на един документ — {@code activeOn}
 * връща целия активен списък наведнъж, а декларацията резолвира по няколко кода на всеки
 * вид (напр. всички сфери на дейност), затова един upfront lookup на вид е по-евтин от
 * повторен за всеки код.
 */
final class NomenclatureLookup {

    private final ReadNomenclature readNomenclature;
    private final Map<NomenclatureType, Map<String, String>> cache = new EnumMap<>(NomenclatureType.class);

    NomenclatureLookup(ReadNomenclature readNomenclature) {
        this.readNomenclature = readNomenclature;
    }

    /** Описанието на кода, или самият код, ако не е намерен активен запис (defensive —
     * не бива непопулярна/оттеглена номенклатурна стойност да събори генерирането на PDF). */
    String describe(NomenclatureType type, String code) {
        return byCode(type).getOrDefault(code, code);
    }

    String describeAll(NomenclatureType type, List<String> codes) {
        return codes.stream().map(code -> describe(type, code)).collect(Collectors.joining(", "));
    }

    private Map<String, String> byCode(NomenclatureType type) {
        return cache.computeIfAbsent(type, t -> readNomenclature.activeOn(t, LocalDate.now(ZoneId.of("Europe/Sofia"))).stream()
                .collect(Collectors.toMap(NomenclatureValue::code, NomenclatureValue::name, (a, b) -> a)));
    }
}
