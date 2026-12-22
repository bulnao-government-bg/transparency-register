package bg.bulnao.trbg.m01.adapter.in.web;

import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

import java.util.regex.Pattern;

// public: виж бележката в NationalIdValidator — Hibernate Validator изисква публичен конструктор.
public class ActIdentifierValidator implements ConstraintValidator<ValidActIdentifier, RegistryRecordController.DraftActRequest> {

    /** Сигнатура на акт от интернет страницата на НС, напр. {@code 51-554-01-179}, {@code 50-454-01-27}. */
    private static final Pattern PARLIAMENT_SIGNATURE = Pattern.compile("^\\d{2}-\\d{3}-\\d{2}-\\d{1,5}$");

    /** Номер на консултация от Портала за обществени консултации, напр. {@code 12582-K}, {@code 82-K}. */
    private static final Pattern CONSULTATION_NUMBER = Pattern.compile("^\\d{1,6}-K$");

    @Override
    public boolean isValid(RegistryRecordController.DraftActRequest value, ConstraintValidatorContext context) {
        if (value == null || value.actType() == null || value.actId() == null || value.actId().isBlank()) {
            return true; // actId е по избор (spec: 0..1) — форматът важи само когато е попълнен
        }
        Pattern expected = switch (value.actType()) {
            case "SIGNNA" -> PARLIAMENT_SIGNATURE;
            case "NUMOK" -> CONSULTATION_NUMBER;
            default -> null;
        };
        if (expected == null || expected.matcher(value.actId()).matches()) {
            return true;
        }
        String hint = "SIGNNA".equals(value.actType())
                ? "Очакван формат: NN-NNN-NN-X..X (напр. 51-554-01-179)."
                : "Очакван формат: X..X-K (напр. 12582-K).";
        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate("Невалиден идентификатор на акта. " + hint)
                .addPropertyNode("actId")
                .addConstraintViolation();
        return false;
    }
}
