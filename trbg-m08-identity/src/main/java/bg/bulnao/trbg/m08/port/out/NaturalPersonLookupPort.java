package bg.bulnao.trbg.m08.port.out;

import bg.bulnao.trbg.m08.domain.NaturalPersonLookup;

/**
 * Справка за имената на физическо лице по ЕГН/ЛНЧ в първичен регистър (ГРАО/МВР през RegiX, М09) —
 * ползвана при регистрация на потребител, след като еАвт е доказал самоличността: потребителят не
 * въвежда имената си, взимат се от регистъра. Реален адаптер: {@code RegixNaturalPersonLookupAdapter}
 * (при {@code trbg.eauth.mode=saml}); dev заглушка: {@code MockNaturalPersonLookupAdapter}.
 */
public interface NaturalPersonLookupPort {

    /** Никога не хвърля при недостъпен регистър — връща {@link NaturalPersonLookup.Status#UNAVAILABLE}. */
    NaturalPersonLookup lookup(String personIdentifier);
}
