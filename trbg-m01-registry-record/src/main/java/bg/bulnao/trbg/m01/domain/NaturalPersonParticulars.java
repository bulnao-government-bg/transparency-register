package bg.bulnao.trbg.m01.domain;

import java.util.Objects;
import java.util.Optional;

/**
 * Обстоятелства за физическо лице (чл. 5, ал. 2 от Наредбата) — поле
 * "naturalPerson" от "Lobbyist" обекта в спецификацията на вписването
 * (ekranRegistyr.xlsx, лист "form"). Полетата "сфера на дейност"/"област на
 * интерес" вече НЕ са тук — станаха многозначни ({@code policyAreas}/
 * {@code areaOfInterest}) и живеят на ниво {@link RegistryRecord} (общи и за
 * двата вида партида, spec: полета на "Lobbyist", не на "naturalPerson").
 *
 * @param person               идентификационни данни (identifierType/identifier/име) — чл. 20 ЗППИ: identifier не влиза в публичните проекции
 * @param email                електронен адрес
 * @param mobilePhone          мобилен телефон
 * @param numPersons           ако ФЛ е ЕТ/предприемач — брой лица, ангажирани за представителство (по избор per spec)
 */
public record NaturalPersonParticulars(
        Person person,
        String email,
        String mobilePhone,
        Optional<Integer> numPersons
) implements Particulars {

    public NaturalPersonParticulars {
        Objects.requireNonNull(person, "person");
        Objects.requireNonNull(email, "email");
        Objects.requireNonNull(mobilePhone, "mobilePhone");
        numPersons = numPersons == null ? Optional.empty() : numPersons;
    }

    @Override
    public EntryType entryType() {
        return EntryType.NATURAL_PERSON;
    }
}
