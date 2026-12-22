package bg.bulnao.trbg.m01.domain;

/**
 * Вписани обстоятелства (чл. 14 ЗППИ; чл. 5, ал. 2–3 от Наредбата) — различен набор
 * полета за физическо и за юридическо лице. Номенклатурните полета (сфера на дейност,
 * правна форма и т.н.) се посочват чрез код от М11, не като свободен текст
 * (чл. 11, ал. 6 НОИИСРЕАУ).
 */
public sealed interface Particulars permits NaturalPersonParticulars, LegalEntityParticulars {

    EntryType entryType();

    /** Декларираният е-адрес за кореспонденция (може да е null/празен). */
    String email();

    /** Име на лицето/наименование на дружеството — за текстове на уведомления. */
    default String displayName() {
        return switch (this) {
            case NaturalPersonParticulars np -> np.person().fullName();
            case LegalEntityParticulars lp -> lp.identity().companyName();
        };
    }
}
