package bg.bulnao.trbg.m01.domain;

import java.util.List;
import java.util.Objects;

/**
 * Обстоятелства за юридическо лице (чл. 5, ал. 3 от Наредбата) — поле
 * "legalPerson" от "Lobbyist" обекта в спецификацията на вписването
 * (ekranRegistyr.xlsx, лист "form"). Полетата "сфера на дейност"/"област на
 * интерес" вече НЕ са тук — вижте бележката в {@link NaturalPersonParticulars}.
 *
 * @param identity         идентификационни данни на дружеството (държава по регистрация, орган по регистрация, ЕИК/чужд код, наименование)
 * @param representatives  законните представители или упълномощени да представляват организацията лица (spec: 1..*, пълни лица — не само имена)
 * @param email             електронен адрес
 * @param mobilePhone       мобилен телефон
 * @param numPersons        брой служители/ангажирани лица, извършващи представителство на интереси (spec: задължително поле, за разлика от ФЛ)
 */
public record LegalEntityParticulars(
        EntityIdentity identity,
        List<Person> representatives,
        String email,
        String mobilePhone,
        int numPersons
) implements Particulars {

    public LegalEntityParticulars {
        Objects.requireNonNull(identity, "identity");
        representatives = representatives == null ? List.of() : List.copyOf(representatives);
        if (representatives.isEmpty()) {
            throw new IllegalArgumentException("Юридическото лице трябва да посочи поне един представител.");
        }
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(mobilePhone, "mobilePhone");
    }

    @Override
    public EntryType entryType() {
        return EntryType.LEGAL_ENTITY;
    }
}
