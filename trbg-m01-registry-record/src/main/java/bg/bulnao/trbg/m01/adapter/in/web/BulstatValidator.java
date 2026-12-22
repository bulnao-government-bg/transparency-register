package bg.bulnao.trbg.m01.adapter.in.web;

import bg.bulnao.trbg.kernel.BgCompanyIdentifiers;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;

// public: виж бележката в NationalIdValidator — Hibernate Validator изисква публичен конструктор.
public class BulstatValidator implements ConstraintValidator<ValidBulstat, RegistryRecordController.EntityIdentityRequest> {

    @Override
    public boolean isValid(RegistryRecordController.EntityIdentityRequest value, ConstraintValidatorContext context) {
        if (value == null || value.registrationCountry() == null || value.identifier() == null) {
            return true;
        }
        if (!"BG".equals(value.registrationCountry())) {
            return true; // чужд регистър — друг формат на identifier, не БУЛСТАТ
        }
        boolean valid = BgCompanyIdentifiers.isValidBulstat(value.identifier());
        if (!valid) {
            context.disableDefaultConstraintViolation();
            context.buildConstraintViolationWithTemplate(
                            "Невалиден ЕИК/БУЛСТАТ (очакват се 9 или 13 цифри с коректна контролна сума).")
                    .addPropertyNode("identifier")
                    .addConstraintViolation();
        }
        return valid;
    }
}
