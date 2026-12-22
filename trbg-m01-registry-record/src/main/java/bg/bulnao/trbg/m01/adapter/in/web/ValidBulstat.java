package bg.bulnao.trbg.m01.adapter.in.web;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Клас-ниво constraint на {@code EntityIdentityRequest}: при {@code registrationCountry = BG},
 * {@code identifier} трябва да е валиден ЕИК/БУЛСТАТ (9 или 13 цифри с коректна контролна
 * сума). За чужди регистри (различен от BG код на държава) не важи — там {@code identifier}
 * е код/номер на дело по местния регистър, различен формат. Виж {@link BulstatValidator}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = BulstatValidator.class)
@interface ValidBulstat {

    String message() default "Невалиден ЕИК/БУЛСТАТ (9 или 13 цифри с коректна контролна сума).";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
