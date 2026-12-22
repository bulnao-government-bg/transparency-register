package bg.bulnao.trbg.kernel;

import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonValue;

import java.util.Objects;
import java.util.UUID;

/**
 * Уникален регистров идентификатор (УРН/УРИ) по чл. 52б, ал. 1, т. 3 ЗЕУ и
 * чл. 11, ал. 5 НОИИСРЕАУ: непроменим във времето идентификатор на запис/партида.
 *
 * <p>Форматът тук е временен работен вариант (RFC 4122 UUID, версия 4), докато
 * не се фиксира точната методика по Приложение № 3 към НОИИСРЕАУ в
 * техническото задание.
 *
 * <p>ВАЖНО: не се бърка с публичния "регистрационен номер на РИ" по чл. 6, ал. 4
 * от Наредбата, който е отделен, човекочетим бизнес идентификатор
 * (виж {@code m01-registry-record.RegistrationNumber}).
 *
 * <p>{@link #asUuid()}/{@link #of(UUID)} носят {@code @JsonValue}/{@code @JsonCreator} —
 * без тях Jackson (виж {@code kernel.PayloadJson}, споделеният journal payload
 * сериализатор) третира класа като "празен bean" (частното поле {@code value}
 * няма {@code getValue()}) и хвърля {@code InvalidDefinitionException} при всеки
 * опит да сериализира обект, който носи {@code RegistryIdentifier} директно като
 * поле (напр. {@code m02.domain.Declaration#id}) — открито при първото реално
 * пускане на {@code mvn test} в тази среда (М02/М10 тестовете гърмяха с точно
 * тази грешка; М01 се изплъзваше случайно, защото никога не сериализира
 * {@code RegistryIdentifier} директно, само вложени value обекти без него).
 */
public final class RegistryIdentifier {

    private final UUID value;

    private RegistryIdentifier(UUID value) {
        this.value = Objects.requireNonNull(value, "value");
    }

    public static RegistryIdentifier generate() {
        return new RegistryIdentifier(UUID.randomUUID());
    }

    public static RegistryIdentifier of(String text) {
        return new RegistryIdentifier(UUID.fromString(text));
    }

    @JsonCreator
    public static RegistryIdentifier of(UUID uuid) {
        return new RegistryIdentifier(uuid);
    }

    @JsonValue
    public UUID asUuid() {
        return value;
    }

    @Override
    public String toString() {
        return value.toString();
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof RegistryIdentifier that)) return false;
        return value.equals(that.value);
    }

    @Override
    public int hashCode() {
        return value.hashCode();
    }
}
