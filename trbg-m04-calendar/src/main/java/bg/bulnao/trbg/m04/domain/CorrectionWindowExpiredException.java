package bg.bulnao.trbg.m04.domain;

import bg.bulnao.trbg.kernel.DomainException;

/**
 * 3-дневният срок за корекция/оттегляне на среща (чл. 10, ал. 3 от Наредбата) е изтекъл.
 * Подтип на {@link DomainException} — REST слоят го мапва на HTTP 409 (конфликт със
 * състоянието на ресурса), за разлика от обикновено нарушено правило (400).
 */
public class CorrectionWindowExpiredException extends DomainException {

    public CorrectionWindowExpiredException(String message) {
        super(message);
    }
}
