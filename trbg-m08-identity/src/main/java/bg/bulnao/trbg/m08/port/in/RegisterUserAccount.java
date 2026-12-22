package bg.bulnao.trbg.m08.port.in;

import bg.bulnao.trbg.m08.domain.UserAccount;

/**
 * Публична самостоятелна регистрация на потребител за вход — eAuth-базирана
 * (идентификаторът/имената идват от {@code AuthController.eauth/identify},
 * не се въвеждат ръчно). Точно 2 self-signup роли: представител на интереси
 * (веднага активна) и администратор на институция по чл. 5 (чака одобрение
 * от системния Администратор — виж {@link ManageUserAccounts}).
 */
public interface RegisterUserAccount {

    /** Хвърля {@link bg.bulnao.trbg.kernel.DomainException} ако вече има потребител с това ЕГН/ЛНЧ. */
    UserAccount signUpInterestRepresentative(String personIdentifier, String fullName);

    /** Хвърля {@link bg.bulnao.trbg.kernel.DomainException} ако вече има потребител с това ЕГН/ЛНЧ.
     * {@code email} е задължителен — единственият канал за уведомяване при отказ. */
    UserAccount signUpInstitutionAdmin(String personIdentifier, String fullName, String authorityBodyCode,
                                        byte[] authorizationOrderDocument, String email);
}
