package bg.bulnao.trbg.m08.port.out;

import bg.bulnao.trbg.kernel.Actor;

/**
 * Уведомяване по e-mail на заявител за решението по заявка за роля, изискваща одобрение
 * ({@code INSTITUTION_ADMIN}) — е-пощата е единственият канал: при отказ акаунтът е
 * {@code active=false}, а при одобрение заявителят още не знае, че може да влезе.
 *
 * <p>Реализира се в {@code trbg-app} (не тук), за да НЕ създаде кръгова
 * зависимост M08↔M10 — M10 вече зависи от M08 (за {@code CurrentActor}), затова
 * M08 не може директно да зависи от M10 за изпращане на известия (виж
 * {@code RegistryRecordAccessAdapter} в trbg-app за огледалния случай М01↔М10).
 */
public interface SignupDecisionNotifierPort {

    void notifyRejected(String email, String fullName, String reason, Actor actor);

    /** {@code authorityBodyCode} — кодът на институцията (номенклатура AREAOFINTEREST). */
    void notifyInstitutionAdminApproved(String email, String fullName, String authorityBodyCode, Actor actor);
}
