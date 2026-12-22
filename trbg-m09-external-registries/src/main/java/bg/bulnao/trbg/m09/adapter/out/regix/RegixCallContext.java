package bg.bulnao.trbg.m09.adapter.out.regix;

import bg.bulnao.trbg.m09.domain.LookupContext;

/**
 * Служебната информация (CallContext), специфична за конкретната справка —
 * съчетава се със статичната идентичност от {@link RegixProperties}. Виж
 * таблицата в docs/regix-integration.md § CallContext.
 *
 * @param serviceUri                    номер на преписка / id на черновата / рег. номер на партидата
 * @param serviceType                   вид на дейността (административна услуга / проверовъчна дейност)
 * @param lawReason                     правно основание (различно за вписване vs равнение)
 * @param employeeAdditionalIdentifier  id на текущия потребител ({@code user_account.id}); празно за автоматичните цикли (М03)
 */
public record RegixCallContext(String serviceUri, String serviceType, String lawReason,
                                String employeeAdditionalIdentifier) {

    public static RegixCallContext registration(String draftReference, String lawReason, String userAccountId) {
        return new RegixCallContext(draftReference,
                "Проверовъчна дейност вписване/промяна в Регистърът за прозрачност по чл. 12, ал. 2 от ЗППИ",
                lawReason, userAccountId);
    }

    public static RegixCallContext reconciliation(String registrationNumber, String lawReason) {
        return new RegixCallContext(registrationNumber,
                "Проверовъчна дейност — по чл. 5, ал. 9 и чл. 8, ал. 2 от Наредба № Н-1 от 8.07.2026 г. за Регистъра за прозрачност",
                lawReason, null);
    }

    /** ServiceURI е задължителен за RegiX — при липсваща референция подаваме плейсхолдър. */
    static RegixCallContext from(LookupContext ctx, RegixProperties props) {
        String ref = ctx.serviceReference() == null || ctx.serviceReference().isBlank()
                ? "без-преписка" : ctx.serviceReference();
        return ctx.purpose() == LookupContext.Purpose.RECONCILIATION
                ? reconciliation(ref, props.lawReasonReconcile())
                : registration(ref, props.lawReason(), ctx.operatorReference());
    }
}
