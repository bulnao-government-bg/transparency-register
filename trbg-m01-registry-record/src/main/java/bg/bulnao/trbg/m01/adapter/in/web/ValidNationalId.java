package bg.bulnao.trbg.m01.adapter.in.web;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Клас-ниво constraint за {@code identifierType}+{@code identifier} двойката (TYPEID
 * номенклатура, М11) — форматът/checksum-ът на {@code identifier} зависи от избраната
 * стойност на {@code identifierType}, затова не може да е обикновен field-level constraint.
 * Виж {@link NationalIdValidator} и {@link NationalIdBearing}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = NationalIdValidator.class)
@interface ValidNationalId {

    String message() default "Невалиден ЕГН/ЛНЧ/дата на раждане за посочения вид идентификатор.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
