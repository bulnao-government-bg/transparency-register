package bg.bulnao.trbg.m08.adapter.in.security.saml;

import bg.bulnao.trbg.kernel.DomainException;
import bg.bulnao.trbg.m08.domain.VerifiedIdentity;
import org.springframework.security.saml2.provider.service.authentication.Saml2AuthenticatedPrincipal;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Извлича доказаната самоличност от валидирания SAML assertion на еАвт. {@code personIdentifier} е ETSI
 * идентификатор {@code <тип><държава>-<номер>} (виж egov.citizen.xsd); приемаме САМО български ЕГН
 * ({@code PNOBG-}). Строгостта е нарочна: преди префиксът се отрязваше за всяка държава, така че чужд eIDAS
 * идентификатор като {@code PNODE-1010101010} ставаше {@code 1010101010} — същото като български ЕГН, т.е.
 * вход в чужд акаунт. ЛНЧ (чужденци) се добавя, щом има тестов потребител, показващ с какъв префикс го праща еАвт.
 */
final class EauthIdentityParser {

    static final String PERSON_IDENTIFIER_ATTRIBUTE = "urn:egov:bg:eauth:2.0:attributes:personIdentifier";
    static final String PERSON_NAME_ATTRIBUTE = "urn:egov:bg:eauth:2.0:attributes:personName";
    private static final Pattern BULGARIAN_EGN = Pattern.compile("PNOBG-(\\d{10})");

    private EauthIdentityParser() {
    }

    static VerifiedIdentity parse(Saml2AuthenticatedPrincipal principal) {
        String raw = principal.getFirstAttribute(PERSON_IDENTIFIER_ATTRIBUTE);
        if (raw == null || raw.isBlank()) {
            throw new DomainException("Отговорът от еАвт не съдържа задължителния атрибут personIdentifier.");
        }
        return parse(raw, principal.getAttribute(PERSON_NAME_ATTRIBUTE));
    }

    static VerifiedIdentity parse(String rawPersonIdentifier, List<Object> personNameValues) {
        Matcher matcher = BULGARIAN_EGN.matcher(rawPersonIdentifier.trim());
        if (!matcher.matches()) {
            throw new DomainException("Поддържа се вход само с български ЕГН през еАвтентикация.");
        }
        return new VerifiedIdentity(matcher.group(1), joinNames(personNameValues));
    }

    /** еАвт може да върне имената като няколко стойности (напр. „Иван Тодоров" + „Георгиев") — слепваме ги. */
    private static String joinNames(List<Object> values) {
        if (values == null) {
            return null;
        }
        String joined = values.stream().map(String::valueOf).map(String::trim).filter(s -> !s.isEmpty())
                .collect(Collectors.joining(" "));
        return joined.isEmpty() ? null : joined;
    }
}
