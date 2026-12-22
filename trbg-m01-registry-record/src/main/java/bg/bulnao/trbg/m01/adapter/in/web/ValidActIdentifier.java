package bg.bulnao.trbg.m01.adapter.in.web;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Клас-ниво constraint на {@code DraftActRequest}: форматът на {@code actId} зависи от
 * {@code actType} (ACTTYPE номенклатура, М11) — {@code SIGNNA} (сигнатура на акт от
 * parliament.bg) очаква {@code NN-NNN-NN-X..X}, {@code NUMOK} (номер на консултация от
 * strategy.bg) очаква {@code X..X-K}. Виж {@link ActIdentifierValidator}.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Constraint(validatedBy = ActIdentifierValidator.class)
@interface ValidActIdentifier {

    String message() default "Невалиден формат на идентификатора за избрания вид акт.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
