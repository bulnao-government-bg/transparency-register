package bg.bulnao.trbg.m09.port.in;

import bg.bulnao.trbg.kernel.Actor;
import bg.bulnao.trbg.kernel.RegistryIdentifier;

/**
 * Проверка на законно представителство на ЮЛ чрез Търговския регистър/РЮЛНЦ
 * (чл. 24 ЗЕУ — овластяване; ползва се при вписване чрез упълномощено лице,
 * когато принципалът е ЮЛ, за насрещна проверка на подписалия от негово име).
 */
public interface VerifyLegalRepresentation {

    /**
     * @param registryRecordId          партидата, по повод на която е справката (за журнала)
     * @param registrationCode          ЕИК/регистрационен код на ЮЛ
     * @param representativeNationalId  ЕГН/ЛНЧ на лицето, което твърди, че представлява ЮЛ
     */
    Outcome verify(RegistryIdentifier registryRecordId, String registrationCode,
                    String representativeNationalId, Actor actor);

    enum Outcome {
        /** Лицето фигурира като представляващ в ТР/РЮЛНЦ. */
        CONFIRMED,
        /** Регистърът е достъпен, но лицето не фигурира като представляващ. */
        NOT_CONFIRMED,
        /** Външният регистър е недостъпен — деградирал режим, без заключение. */
        UNAVAILABLE
    }
}
