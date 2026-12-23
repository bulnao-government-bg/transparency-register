package bg.bulnao.trbg.m01.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;
import bg.bulnao.trbg.m01.domain.RegistrationNumber;

/**
 * Служебни действия на длъжностните лица по чл. 3 от Наредбата върху вписване
 * в процес на проверка (чл. 7 от Наредбата). Извиква се от М03 — М01 остава
 * единственият модул, който мутира и журнализира агрегата (виж бележката в
 * {@code RegistryRecord}: "Роли и потребители: Вътрешен модул — достъпен само
 * чрез програмните интерфейси на модулите М02, М03, М06, М07").
 */
public interface ReviewSubmission {

    /** Поставяне в проверка при вписване чрез упълномощено лице (чл. 7, ал. 1). */
    void markUnderReview(RegistryIdentifier id, Actor actor);

    /** Одобряване и вписване след преглед (чл. 7, ал. 1) — само партида, която очаква преглед. */
    RegistrationNumber approve(RegistryIdentifier id, Actor actor);

    /** Указания за отстраняване на нередовности (чл. 7, ал. 2). */
    void requestCorrections(RegistryIdentifier id, String instructions, Actor actor);

    /** Автоматично заличаване на заявените данни при неизпълнение в срок (чл. 7, ал. 3). */
    void deleteSubmissionData(RegistryIdentifier id, String reason, Actor actor);
}
