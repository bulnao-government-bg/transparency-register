package bg.bulnao.trbg.m01.domain;

import java.util.Objects;

/**
 * Идентификационни данни на юридическо лице — споделен стойностен обект,
 * ползван и за представителя на интереси, когато е юридическо лице
 * ({@link LegalEntityParticulars}), и за юридическото лице възложител при
 * възмездно представителство ({@link LegalEntityPrincipal}) — и на двете
 * места спецификацията (ekranRegistyr.xlsx, лист "form") изисква само тези
 * четири полета (за възложителя — без представители/контакти/брой лица).
 *
 * @param registrationCountry     код от номенклатура COUNTRY (М11), по подразбиране BG
 * @param registeringAuthorityName наименование на органа по регистрация (spec поле "Given Name" под Legal Person — подвеждащо име в оригиналната спецификация, вижте описанието й)
 * @param identifier               ЕИК/БУЛСТАТ (BG) или код/номер на дело в чуждия регистриращ орган
 * @param companyName              наименование и правна форма (правната форма е част от свободния текст тук, не отделно поле — по спецификацията)
 */
public record EntityIdentity(
        String registrationCountry,
        String registeringAuthorityName,
        String identifier,
        String companyName
) {

    public EntityIdentity {
        Objects.requireNonNull(registrationCountry, "registrationCountry");
        Objects.requireNonNull(registeringAuthorityName, "registeringAuthorityName");
        Objects.requireNonNull(identifier, "identifier");
        Objects.requireNonNull(companyName, "companyName");
    }
}
