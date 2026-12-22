package bg.bulnao.trbg.m01.adapter.in.web;

/**
 * Общ "поглед" върху request record-и, които носят {@code identifierType}+{@code identifier}
 * двойка по TYPEID номенклатурата (М11) — {@code PersonRequest} (самостоятелно ФЛ,
 * {@code min=10, max=10}) и {@code RepresentativeRequest} (представител на ЮЛ, {@code max=255}).
 * Позволява на {@link NationalIdValidator} да работи с двата record типа без reflection.
 */
interface NationalIdBearing {

    String identifierType();

    String identifier();
}
