package bg.bulnao.trbg.m11.domain;

import bg.bulnao.trbg.kernel.RegistryIdentifier;

import java.time.LocalDate;
import java.util.Objects;
import java.util.Optional;

/**
 * Една версионирана стойност от контролиран речник. Старите стойности остават
 * валидни за исторически записи дори след деактивиране (чл. 11, ал. 6 НОИИСРЕАУ:
 * версиониране на номенклатурите с период на валидност).
 */
public final class NomenclatureValue {

    private final RegistryIdentifier id;
    private final NomenclatureType type;
    private final String code;
    private final String name;
    private final LocalDate validFrom;
    private final LocalDate validUntil; // null = все още активна
    private final int sortOrder;

    public NomenclatureValue(RegistryIdentifier id, NomenclatureType type, String code,
                              String name, LocalDate validFrom, LocalDate validUntil) {
        this(id, type, code, name, validFrom, validUntil, 0);
    }

    public NomenclatureValue(RegistryIdentifier id, NomenclatureType type, String code,
                              String name, LocalDate validFrom, LocalDate validUntil, int sortOrder) {
        this.id = Objects.requireNonNull(id, "id");
        this.type = Objects.requireNonNull(type, "type");
        this.code = Objects.requireNonNull(code, "code");
        this.name = Objects.requireNonNull(name, "name");
        this.validFrom = Objects.requireNonNull(validFrom, "validFrom");
        this.validUntil = validUntil;
        this.sortOrder = sortOrder;
    }

    public boolean isActiveOn(LocalDate date) {
        boolean started = !date.isBefore(validFrom);
        boolean notEnded = validUntil == null || date.isBefore(validUntil);
        return started && notEnded;
    }

    /** Нова версия на стойността с зададен край на валидност (не мутира текущия обект). */
    public NomenclatureValue deactivated(LocalDate validUntil) {
        Objects.requireNonNull(validUntil, "validUntil");
        if (!validUntil.isAfter(validFrom)) {
            throw new IllegalArgumentException(
                    "Крайната дата на валидност трябва да е след началната (" + validFrom + ").");
        }
        return new NomenclatureValue(id, type, code, name, validFrom, validUntil, sortOrder);
    }

    /** Ред на показване в падащите менюта и в администраторския списък — чиста
     * витринна метаданна, не версионирана факт (за разлика от {@link #deactivated}). */
    public NomenclatureValue withSortOrder(int newSortOrder) {
        return new NomenclatureValue(id, type, code, name, validFrom, validUntil, newSortOrder);
    }

    public RegistryIdentifier id() { return id; }
    public NomenclatureType type() { return type; }
    public String code() { return code; }
    public String name() { return name; }
    public LocalDate validFrom() { return validFrom; }
    public Optional<LocalDate> validUntil() { return Optional.ofNullable(validUntil); }
    public int sortOrder() { return sortOrder; }
}

