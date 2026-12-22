package bg.bulnao.trbg.m01.adapter.in.web;

import bg.bulnao.trbg.kernel.BgNationalIdentifiers;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

/**
 * Проверява {@code identifier} спрямо {@code identifierType} (TYPEID номенклатура, М11):
 * {@code EGN} — 10 цифри + контролна сума; {@code LNZ} (ЛНЧ) — само формат (10 цифри, виж
 * {@link BgNationalIdentifiers#isValidLnchFormat}); {@code OTHER} (дата на раждане) — реална
 * ISO-8601 дата. Друг вид се отхвърля — по вида се решава контролната сума, проверката за
 * дубликат и в кой регистър се търси лицето. Нов вид в номенклатурата иска промяна тук.
 */
// public: Hibernate Validator инстанцира validator-и през Class.getConstructor() (само ПУБЛИЧНИ
// конструктори) — package-private клас получава package-private implicit конструктор и
// инстанцирането гърми с NoSuchMethodException (хванато от RegistryRecordControllerValidationTest).
public class NationalIdValidator implements ConstraintValidator<ValidNationalId, NationalIdBearing> {

    @Override
    public boolean isValid(NationalIdBearing value, ConstraintValidatorContext context) {
        if (value == null || value.identifierType() == null || value.identifier() == null) {
            return true; // @NotBlank на отделните полета носи тази грешка
        }
        String type = BgNationalIdentifiers.canonicalTypeId(value.identifierType());
        if (type == null) {
            return reject(context, "identifierType", "Непознат вид идентификатор (допустими: EGN, LNZ, OTHER).");
        }
        return switch (type) {
            case "EGN" -> BgNationalIdentifiers.isValidEgn(value.identifier())
                    || reject(context, "identifier", "Невалидно ЕГН (10 цифри с коректна контролна сума).");
            case "LNZ" -> BgNationalIdentifiers.isValidLnchFormat(value.identifier())
                    || reject(context, "identifier", "Невалиден ЛНЧ (очакват се точно 10 цифри).");
            default -> BgNationalIdentifiers.isValidIsoDate(value.identifier())
                    || reject(context, "identifier", "Невалидна дата на раждане (формат ГГГГ-ММ-ДД).");
        };
    }

    private static boolean reject(ConstraintValidatorContext context, String property, String message) {
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(message)
                .addPropertyNode(property)
                .addConstraintViolation();
        return false;
    }
}
